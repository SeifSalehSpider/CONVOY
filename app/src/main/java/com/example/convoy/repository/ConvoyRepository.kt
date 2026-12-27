package com.example.convoy.repository

import android.content.Context
import com.example.convoy.BuildConfig
import com.example.convoy.model.Convoy
import com.example.convoy.model.ConvoyMember
import com.example.convoy.model.ConvoyRole
import com.example.convoy.model.Destination
import com.example.convoy.model.DestinationStop
import com.example.convoy.model.MemberLocation
import com.example.convoy.model.User
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Maximum time a destination write waits for the RTDB ack before falling back to local state. */
private const val CLOUD_WRITE_TIMEOUT_MILLIS = 8_000L

object ConvoyRepository {
    private val _activeConvoy = MutableStateFlow<Convoy?>(null)
    val activeConvoy: StateFlow<Convoy?> = _activeConvoy.asStateFlow()

    private var firebaseDb: FirebaseDatabase? = null
    private var activeValueEventListener: ValueEventListener? = null
    private var currentConvoyId: String? = null
    private var initialized = false

    /**
     * Initialises local persistence and (if configured) Firebase Database.
     * Safe to call from Application.onCreate().
     */
    @Synchronized
    fun init(context: Context) {
        LocalDatabase.init(context)
        if (initialized) return
        initialized = true
        firebaseDb = try {
            FirebaseDatabase.getInstance()
        } catch (_: Exception) {
            null
        }
    }

    /** Restores the last active convoy for the signed-in user after an app restart. */
    fun restoreForCurrentUser() {
        val user = AuthRepository.currentUser.value ?: return
        val convoyId = LocalDatabase.getActiveConvoyId(user.userId) ?: return
        val db = firebaseDb
        if (db != null) {
            observeConvoy(convoyId)
        } else {
            val convoy = LocalDatabase.loadConvoy(convoyId)
            if (convoy != null && convoy.members.containsKey(user.userId)) {
                _activeConvoy.value = convoy
            } else {
                LocalDatabase.clearActiveConvoy()
            }
        }
    }

    private fun generateInvitationCode(): String {
        val allowedChars = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        return (1..6)
            .map { allowedChars.random() }
            .joinToString("")
    }

    private fun generateUniqueLocalCode(): String {
        repeat(20) {
            val code = generateInvitationCode()
            if (!LocalDatabase.isCodeTaken(code)) return code
        }
        return generateInvitationCode()
    }

    suspend fun createConvoy(name: String, leaderUser: User): Convoy {
        if (name.isBlank()) throw IllegalArgumentException("Convoy name is required")
        val cleanName = name.trim().take(60)
        val convoyId = "convoy_${UUID.randomUUID().toString().take(8)}"
        val db = firebaseDb

        val leaderMember = ConvoyMember(
            userId = leaderUser.userId,
            username = leaderUser.username,
            role = ConvoyRole.LEADER,
            vehicleInfo = leaderUser.vehicleInfo,
            joinedAt = System.currentTimeMillis(),
            isOnline = true
        )

        if (db != null) {
            var code = generateInvitationCode()
            var attempts = 0
            while (attempts < 5) {
                val existing = db.reference.child("codes").child(code).get().awaitDatabase()
                if (!existing.exists()) break
                code = generateInvitationCode()
                attempts++
            }
            val convoy = Convoy(
                convoyId = convoyId,
                name = cleanName,
                leaderId = leaderUser.userId,
                invitationCode = code,
                createdAt = System.currentTimeMillis(),
                destination = null,
                members = mapOf(leaderUser.userId to leaderMember)
            )
            db.reference.child("convoys").child(convoyId).setValue(convoy).awaitDatabase()
            db.reference.child("codes").child(code).setValue(convoyId).awaitDatabase()
            setMemberPresence(db, convoyId, leaderUser.userId)
            // Reverse index used by AccountCleanup on deletion / recovery.
            runCatching {
                db.reference.child("userConvoys").child(leaderUser.userId).child(convoyId).setValue(true).awaitDatabase()
            }
            _activeConvoy.value = convoy
            LocalDatabase.setActiveConvoy(convoyId, leaderUser.userId)
            observeConvoy(convoyId)
            return convoy
        }

        // Local mode: fully persisted on device.
        val code = generateUniqueLocalCode()
        val convoy = Convoy(
            convoyId = convoyId,
            name = cleanName,
            leaderId = leaderUser.userId,
            invitationCode = code,
            createdAt = System.currentTimeMillis(),
            destination = null,
            members = mapOf(leaderUser.userId to leaderMember)
        )
        LocalDatabase.saveConvoy(convoy)
        LocalDatabase.setActiveConvoy(convoyId, leaderUser.userId)
        _activeConvoy.value = convoy
        return convoy
    }

    suspend fun joinConvoyByCode(code: String, user: User): Result<Convoy> {
        val uppercaseCode = code.trim().uppercase()
        if (uppercaseCode.length != 6) {
            return Result.failure(IllegalArgumentException("The convoy code must contain 6 characters"))
        }
        val db = firebaseDb
        if (db != null) {
            return try {
                val codeSnapshot = db.reference.child("codes").child(uppercaseCode).get().awaitDatabase()
                val convoyId = codeSnapshot.getValue(String::class.java)
                    ?: return Result.failure(IllegalArgumentException("Convoy code not found"))

                val convoyRef = db.reference.child("convoys").child(convoyId)
                val newMember = ConvoyMember(
                    userId = user.userId,
                    username = user.username,
                    role = ConvoyRole.MEMBER,
                    vehicleInfo = user.vehicleInfo,
                    joinedAt = System.currentTimeMillis(),
                    isOnline = true
                )
                // With the deployed security rules a non-member cannot read the convoy node,
                // so add our own membership first, then read the convoy to verify the code and
                // roll back if it is stale.
                val memberRef = convoyRef.child("members").child(user.userId)
                try {
                    memberRef.setValue(newMember).awaitDatabase()
                    val convoy = convoyRef.get().awaitDatabase().getValue(Convoy::class.java)
                    if (convoy == null || !convoy.invitationCode.equals(uppercaseCode, ignoreCase = true)) {
                        runCatching { memberRef.removeValue().awaitDatabase() }
                        return Result.failure(IllegalArgumentException("Convoy is no longer available"))
                    }
                    setMemberPresence(db, convoyId, user.userId)
                    runCatching {
                        db.reference.child("userConvoys").child(user.userId).child(convoyId).setValue(true).awaitDatabase()
                    }
                    LocalDatabase.setActiveConvoy(convoyId, user.userId)
                    observeConvoy(convoyId)
                    val joinedConvoy = convoy.copy(
                        members = convoy.members + (user.userId to newMember)
                    )
                    _activeConvoy.value = joinedConvoy
                    Result.success(joinedConvoy)
                } catch (e: Exception) {
                    runCatching { memberRef.removeValue() }
                    Result.failure(IllegalArgumentException("Convoy is no longer available", e))
                }
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        // Local mode
        val convoyId = LocalDatabase.findConvoyIdByCode(uppercaseCode)
            ?: return Result.failure(IllegalArgumentException("Convoy code not found"))
        val convoy = LocalDatabase.loadConvoy(convoyId)
            ?: return Result.failure(IllegalArgumentException("Convoy is no longer available"))
        if (convoy.members.containsKey(user.userId)) {
            LocalDatabase.setActiveConvoy(convoyId, user.userId)
            _activeConvoy.value = convoy
            return Result.success(convoy)
        }
        val newMember = ConvoyMember(
            userId = user.userId,
            username = user.username,
            role = ConvoyRole.MEMBER,
            vehicleInfo = user.vehicleInfo,
            joinedAt = System.currentTimeMillis(),
            isOnline = true
        )
        val updatedConvoy = convoy.copy(members = convoy.members + (user.userId to newMember))
        LocalDatabase.saveConvoy(updatedConvoy)
        LocalDatabase.setActiveConvoy(convoyId, user.userId)
        _activeConvoy.value = updatedConvoy
        return Result.success(updatedConvoy)
    }

    fun observeConvoy(convoyId: String) {
        if (currentConvoyId == convoyId) return
        val db = firebaseDb ?: return
        activeValueEventListener?.let {
            db.reference.child("convoys").child(currentConvoyId ?: "").removeEventListener(it)
        }
        currentConvoyId = convoyId

        activeValueEventListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val convoy = snapshot.getValue(Convoy::class.java)
                if (convoy != null) {
                    _activeConvoy.value = convoy
                    convoy.members[AuthRepository.getCurrentUserId()]?.let {
                        LocalDatabase.setActiveConvoy(convoyId, AuthRepository.getCurrentUserId())
                    }
                }
            }

            override fun onCancelled(error: DatabaseError) {
                // e.g. removed from the convoy (security rules deny access)
                if (_activeConvoy.value?.convoyId == convoyId || currentConvoyId == convoyId) {
                    _activeConvoy.value = null
                    if (LocalDatabase.getActiveConvoyId(AuthRepository.getCurrentUserId()) == convoyId) {
                        LocalDatabase.clearActiveConvoy()
                    }
                }
            }
        }

        db.reference.child("convoys").child(convoyId).addValueEventListener(activeValueEventListener!!)
    }

    suspend fun setDestination(convoyId: String, destination: Destination): Result<Unit> {
        val current = _activeConvoy.value
            ?: return Result.failure(IllegalStateException("No active convoy"))
        if (current.convoyId != convoyId) {
            return Result.failure(IllegalStateException("The active convoy changed"))
        }
        val database = firebaseDb
        if (database == null && BuildConfig.FIREBASE_CONFIGURED) {
            return Result.failure(IllegalStateException("Firebase database is unavailable"))
        }
        return try {
            // Wait at most CLOUD_WRITE_TIMEOUT_MILLIS for the RTDB acknowledgement. If the
            // device is offline, the Firebase SDK keeps the pending write and flushes it on
            // reconnect; applying it locally meanwhile keeps the "Sharing…" UI from hanging.
            if (database != null) {
                withTimeoutOrNull(CLOUD_WRITE_TIMEOUT_MILLIS) {
                    database.reference.child("convoys").child(convoyId).child("destination")
                        .setValue(destination).awaitDatabase()
                }
            }
            applyLocalDestination(convoyId, destination)
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    suspend fun clearDestination(convoyId: String): Result<Unit> {
        val current = _activeConvoy.value
            ?: return Result.failure(IllegalStateException("No active convoy"))
        if (current.convoyId != convoyId) {
            return Result.failure(IllegalStateException("The active convoy changed"))
        }
        val database = firebaseDb
        if (database == null && BuildConfig.FIREBASE_CONFIGURED) {
            return Result.failure(IllegalStateException("Firebase database is unavailable"))
        }
        return try {
            if (database != null) {
                withTimeoutOrNull(CLOUD_WRITE_TIMEOUT_MILLIS) {
                    database.reference.child("convoys").child(convoyId).child("destination")
                        .removeValue().awaitDatabase()
                }
            }
            applyLocalDestination(convoyId, null)
            Result.success(Unit)
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            Result.failure(e)
        }
    }

    private fun applyLocalDestination(convoyId: String, destination: Destination?) {
        _activeConvoy.value?.takeIf { it.convoyId == convoyId }?.let { latest ->
            val updated = latest.copy(destination = destination)
            _activeConvoy.value = updated
            LocalDatabase.saveConvoy(updated)
        }
    }

    suspend fun addDestinationStop(convoyId: String, stop: DestinationStop): Result<Unit> {
        val destination = _activeConvoy.value?.destination
            ?: return Result.failure(IllegalStateException("Set a convoy destination first"))
        if (destination.stops.any { it.stopId == stop.stopId }) {
            return Result.failure(IllegalArgumentException("This stop has already been added"))
        }
        return setDestination(convoyId, destination.copy(stops = destination.stops + stop))
    }

    fun updateMemberLocation(convoyId: String, userId: String, location: MemberLocation) {
        val current = _activeConvoy.value ?: return
        val member = current.members[userId] ?: return
        val updatedMember = member.copy(location = location, isOnline = true)
        val updatedMembers = current.members + (userId to updatedMember)
        val updatedConvoy = current.copy(members = updatedMembers)
        _activeConvoy.value = updatedConvoy
        LocalDatabase.saveConvoy(updatedConvoy)

        firebaseDb?.reference?.child("convoys")?.child(convoyId)?.child("members")?.child(userId)?.child("location")?.setValue(location)
    }

    fun transferLeadership(convoyId: String, newLeaderId: String) {
        val current = _activeConvoy.value ?: return
        val oldLeaderId = current.leaderId

        val updatedMembers = current.members.mapValues { (uid, member) ->
            when (uid) {
                newLeaderId -> member.copy(role = ConvoyRole.LEADER)
                oldLeaderId -> member.copy(role = ConvoyRole.MEMBER)
                else -> member
            }
        }

        val updated = current.copy(leaderId = newLeaderId, members = updatedMembers)
        _activeConvoy.value = updated
        LocalDatabase.saveConvoy(updated)

        firebaseDb?.reference?.child("convoys")?.child(convoyId)?.setValue(updated)
    }

    fun leaveConvoy(convoyId: String, userId: String) {
        val current = _activeConvoy.value ?: return
        val updatedMembers = current.members.filterKeys { it != userId }
        if (updatedMembers.isEmpty()) {
            _activeConvoy.value = null
            LocalDatabase.deleteConvoy(current)
            firebaseDb?.reference?.let { root ->
                // Remove convoy-scoped data before the convoy node itself so the leader's
                // permission check (leaderId == auth.uid) still passes.
                root.child("messages").child(convoyId).removeValue()
                root.child("roadReports").child(convoyId).removeValue()
                root.child("ptt").child(convoyId).removeValue()
                root.child("checkpoints").child(convoyId).removeValue()
                root.child("convoys").child(convoyId).removeValue()
                root.child("codes").child(current.invitationCode).removeValue()
                root.child("userConvoys").child(userId).child(convoyId).removeValue()
            }
            stopObserving()
        } else {
            val newLeader = if (current.leaderId == userId) updatedMembers.keys.first() else current.leaderId
            val finalMembers = updatedMembers.mapValues { (id, m) ->
                if (id == newLeader) m.copy(role = ConvoyRole.LEADER) else m.copy(role = ConvoyRole.MEMBER)
            }
            val updated = current.copy(leaderId = newLeader, members = finalMembers)
            _activeConvoy.value = updated
            LocalDatabase.saveConvoy(updated)
            if (LocalDatabase.getActiveConvoyId(userId) == convoyId) LocalDatabase.clearActiveConvoy()
            firebaseDb?.let { db ->
                val convoyRef = db.reference.child("convoys").child(convoyId)
                // Write the promoted/updated members and the new leaderId BEFORE removing our
                // own membership: the security rules only allow a leader to edit other members.
                val updates = mutableMapOf<String, Any?>()
                finalMembers.forEach { (id, member) ->
                    if (id != userId) updates["members/$id"] = member
                }
                if (newLeader != current.leaderId) updates["leaderId"] = newLeader
                if (updates.isNotEmpty()) {
                    runCatching { convoyRef.updateChildren(updates) }
                }
                runCatching { convoyRef.child("members").child(userId).removeValue() }
                runCatching { db.reference.child("userConvoys").child(userId).child(convoyId).removeValue() }
            }
            stopObserving()
        }
    }

    fun stopObserving() {
        firebaseDb?.let { db ->
            activeValueEventListener?.let { db.reference.child("convoys").child(currentConvoyId ?: "").removeEventListener(it) }
        }
        activeValueEventListener = null
        currentConvoyId = null
    }

    /** Clears all in-memory convoy state (called on sign-out / account deletion). */
    fun reset() {
        stopObserving()
        _activeConvoy.value = null
    }

    private fun setMemberPresence(db: FirebaseDatabase, convoyId: String, userId: String) {
        val memberRef = db.reference.child("convoys").child(convoyId).child("members").child(userId)
        memberRef.child("isOnline").setValue(true)
        memberRef.child("isOnline").onDisconnect().setValue(false)
        memberRef.child("location").onDisconnect().removeValue()
    }
}

private suspend fun <T> Task<T>.awaitDatabase(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            if (continuation.isActive) continuation.resume(result)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
    }
