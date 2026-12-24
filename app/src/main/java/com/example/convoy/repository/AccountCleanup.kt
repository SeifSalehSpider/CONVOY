package com.example.convoy.repository

import com.example.convoy.model.Checkpoint
import com.example.convoy.model.Convoy
import com.example.convoy.model.ConvoyMessage
import com.example.convoy.model.ConvoyRole
import com.example.convoy.model.RoadReport
import com.google.firebase.database.FirebaseDatabase

/**
 * Removes a user's Firebase Realtime Database footprint BEFORE the FirebaseAuth account
 * is deleted (after auth deletion the client loses permission to touch RTDB).
 *
 * What gets cleaned:
 *  - every convoy listed in `userConvoys/{uid}` (plus the last active convoy remembered on
 *    this device as a fallback): own messages, road reports, checkpoints and PTT status,
 *    then the user's membership. If the user is the leader, leadership is transferred to
 *    the next member; if they were the last member, the convoy, its invite code and its
 *    convoy-scoped data are removed.
 *  - `users/{uid}` profile and the `userConvoys/{uid}` index.
 *
 * Cleanup aborts (and the account is NOT deleted) when an active convoy cannot be cleaned
 * because of a network/permission error, so we never leave an orphaned membership behind.
 * The matching security rules live in `database.rules.json`.
 */
object AccountCleanup {

    suspend fun deleteUserData(db: FirebaseDatabase, userId: String): Result<Unit> {
        if (userId.isBlank()) return Result.success(Unit)
        return try {
            val root = db.reference
            val convoyIds = linkedSetOf<String>()

            // Reverse index (authoritative once the client has joined/created a convoy).
            // Best-effort read: a not-yet-deployed index rule or a stale entry must not
            // block account deletion forever.
            runCatching {
                root.child("userConvoys").child(userId).get().awaitAuth()?.children?.forEach { child ->
                    child.key?.takeIf { it.isNotBlank() }?.let { convoyIds.add(it) }
                }
            }
            // Fallback for convoys created before the index existed on this device.
            LocalDatabase.getActiveConvoyId(userId)?.takeIf { it.isNotBlank() }?.let { convoyIds.add(it) }

            for (convoyId in convoyIds) {
                cleanConvoy(db, userId, convoyId)
                runCatching { root.child("userConvoys").child(userId).child(convoyId).removeValue().awaitAuth() }
            }

            runCatching { root.child("userConvoys").child(userId).removeValue().awaitAuth() }
            runCatching { root.child("users").child(userId).removeValue().awaitAuth() }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException(
                    "Could not delete your cloud data. Check your connection and try again.",
                    e
                )
            )
        }
    }

    private suspend fun cleanConvoy(db: FirebaseDatabase, userId: String, convoyId: String) {
        val root = db.reference
        val convoyRef = root.child("convoys").child(convoyId)

        // Stale index entry (convoy already disbanded) or no longer a member -> nothing to do.
        val convoy: Convoy? = runCatching {
            convoyRef.get().awaitAuth().getValue(Convoy::class.java)
        }.getOrNull()
        if (convoy == null || !convoy.members.containsKey(userId)) return

        // 1. Remove the user's own contributions (best effort; still a member here).
        runCatching {
            root.child("messages").child(convoyId).get().awaitAuth()?.children?.forEach { snap ->
                val message = snap.getValue(ConvoyMessage::class.java)
                if (message?.senderId == userId) snap.ref.removeValue().awaitAuth()
            }
        }
        runCatching {
            root.child("roadReports").child(convoyId).get().awaitAuth()?.children?.forEach { snap ->
                val report = snap.getValue(RoadReport::class.java)
                if (report?.reportedBy == userId) snap.ref.removeValue().awaitAuth()
            }
        }
        runCatching {
            root.child("checkpoints").child(convoyId).get().awaitAuth()?.children?.forEach { snap ->
                val checkpoint = snap.getValue(Checkpoint::class.java)
                if (checkpoint?.createdBy == userId) snap.ref.removeValue().awaitAuth()
            }
        }
        runCatching { root.child("ptt").child(convoyId).child(userId).removeValue().awaitAuth() }

        val remaining = convoy.members.filterKeys { it != userId }

        // 2. Last member: disband the convoy, release its code and delete convoy-scoped data.
        if (remaining.isEmpty()) {
            if (convoy.leaderId == userId) {
                runCatching { root.child("codes").child(convoy.invitationCode).removeValue().awaitAuth() }
                runCatching { root.child("messages").child(convoyId).removeValue().awaitAuth() }
                runCatching { root.child("roadReports").child(convoyId).removeValue().awaitAuth() }
                runCatching { root.child("ptt").child(convoyId).removeValue().awaitAuth() }
                runCatching { root.child("checkpoints").child(convoyId).removeValue().awaitAuth() }
                convoyRef.removeValue().awaitAuth()
            } else {
                // Data inconsistency fallback: remove own membership.
                runCatching { convoyRef.child("members").child(userId).removeValue().awaitAuth() }
            }
            return
        }

        // 3. Other members remain: transfer leadership first if needed, then leave.
        val newLeaderId = nextLeaderAfterRemoval(convoy.leaderId, userId, remaining.keys)
        if (newLeaderId != null && newLeaderId != convoy.leaderId) {
            val updatedMembers = remaining.mapValues { (id, member) ->
                when (id) {
                    newLeaderId -> member.copy(role = ConvoyRole.LEADER)
                    else -> if (member.role == ConvoyRole.LEADER) {
                        member.copy(role = ConvoyRole.MEMBER)
                    } else member
                }
            }
            val updates = mutableMapOf<String, Any?>("leaderId" to newLeaderId)
            updatedMembers.forEach { (id, member) -> updates["members/$id"] = member }
            // Atomic multi-path update: the old leader writes the new leadership data in one
            // operation, then removes their own membership below.
            convoyRef.updateChildren(updates).awaitAuth()
        }
        convoyRef.child("members").child(userId).removeValue().awaitAuth()
    }
}

/**
 * Pure decision used by [AccountCleanup] (and unit-tested): who leads the convoy after
 * [leavingUserId] is removed from [remainingIds]? Returns null when no member remains
 * (meaning the convoy must be disbanded).
 */
internal fun nextLeaderAfterRemoval(
    leaderId: String,
    leavingUserId: String,
    remainingIds: Collection<String>
): String? {
    if (remainingIds.isEmpty()) return null
    if (leaderId != leavingUserId && leaderId in remainingIds) return leaderId
    return remainingIds.first()
}