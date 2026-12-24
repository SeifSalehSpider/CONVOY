package com.example.convoy.repository

import android.content.Context
import android.content.SharedPreferences
import android.net.Uri
import com.example.convoy.model.User
import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.FacebookAuthProvider
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Single source of truth for the signed-in driver.
 *
 * - When Firebase is configured (google-services.json present) it uses FirebaseAuth
 *   anonymous sessions and can link a Facebook credential to the SAME Firebase UID.
 * - When Firebase is NOT configured the app runs in local mode: the guest profile is
 *   still persisted on device so the session survives app restarts.
 * - The profile fields (name, vehicle, avatar) are always mirrored in SharedPreferences
 *   so they survive restarts even if the network is unavailable.
 */
object AuthRepository {
    private const val PREFS_NAME = "convoy_auth"
    private const val KEY_UID = "uid"
    private const val KEY_NAME = "username"
    private const val KEY_AVATAR = "profile_image"
    private const val KEY_VEHICLE = "vehicle_info"
    private const val KEY_CREATED = "created_at"
    private const val KEY_ANONYMOUS = "is_anonymous"
    private const val KEY_PROVIDERS = "linked_providers"
    private const val KEY_EMAIL = "email"

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private var appContext: Context? = null
    private var prefs: SharedPreferences? = null
    private var firebaseAuth: FirebaseAuth? = null
    private var firebaseDb: FirebaseDatabase? = null
    private var initialized = false

    /** True when Firebase is wired in (google-services.json present at build time). */
    val isFirebaseAvailable: Boolean get() = firebaseAuth != null

    @Synchronized
    fun init(context: Context) {
        if (initialized) return
        initialized = true
        appContext = context.applicationContext
        prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        firebaseAuth = try {
            FirebaseAuth.getInstance()
        } catch (_: Exception) {
            null
        }
        firebaseDb = try {
            FirebaseDatabase.getInstance()
        } catch (_: Exception) {
            null
        }
        restoreSession()
    }

    private fun restoreSession() {
        val cached = loadCachedProfile()
        val fbUser = try {
            firebaseAuth?.currentUser
        } catch (_: Exception) {
            null
        }

        val restored: User? = when {
            fbUser != null -> {
                // Same Firebase UID as the cached profile -> merge local profile fields.
                val sameAccount = cached != null && cached.userId == fbUser.uid
                mergeFirebaseUser(fbUser, if (sameAccount) cached else null)
            }
            // Local mode (no Firebase config): trust the device session.
            firebaseAuth == null && cached != null -> cached
            else -> null
        }
        _currentUser.value = restored
        restored?.let { persist(it) }
        if (restored != null && fbUser != null) hydrateFromCloudAsync(fbUser.uid)
    }

    private fun mergeFirebaseUser(fbUser: FirebaseUser, cached: User?): User {
        val providers = fbUser.providerData.map { it.providerId }.filter { it.isNotBlank() }
        return User(
            userId = fbUser.uid,
            username = (cached?.username?.takeIf { it.isNotBlank() }
                ?: fbUser.displayName?.takeIf { it.isNotBlank() }
                ?: "Driver_${fbUser.uid.take(4)}"),
            // A locally saved avatar (or the cloud copy pulled from RTDB) wins over the
            // Facebook photo URL so a user-selected photo survives restarts.
            profileImage = (cached?.profileImage?.takeIf { it.isNotBlank() }
                ?: fbUser.photoUrl?.toString()?.takeIf { it.isNotBlank() }
                ?: ""),
            vehicleInfo = cached?.vehicleInfo ?: "",
            createdAt = cached?.createdAt ?: System.currentTimeMillis(),
            isAnonymous = fbUser.isAnonymous,
            linkedProviders = providers,
            email = fbUser.email ?: cached?.email ?: ""
        )
    }

    // ---------------------------------------------------------------------
    // Sign-in / sign-up
    // ---------------------------------------------------------------------

    /**
     * Signs in as a guest. Keeps the existing Firebase anonymous UID if one is already
     * active; otherwise creates a new one. Profile is persisted locally either way.
     */
    suspend fun signInGuest(username: String, vehicleInfo: String): User {
        ProfileRules.validate(username, vehicleInfo)?.let { throw IllegalArgumentException(it) }
        val name = ProfileRules.normalize(username)
        val vehicle = ProfileRules.normalize(vehicleInfo)

        val auth = firebaseAuth
        val fbUser: FirebaseUser? = if (auth != null) {
            auth.currentUser ?: auth.signInAnonymously().awaitAuth().user
                ?: throw IllegalStateException("Anonymous sign-in failed")
        } else {
            null
        }

        val uid = fbUser?.uid ?: "guest_${UUID.randomUUID()}"
        val user = User(
            userId = uid,
            username = name,
            profileImage = fbUser?.photoUrl?.toString() ?: "",
            vehicleInfo = vehicle,
            createdAt = System.currentTimeMillis(),
            isAnonymous = fbUser?.isAnonymous ?: true,
            linkedProviders = fbUser?.providerData?.map { it.providerId }?.filter { it.isNotBlank() } ?: emptyList(),
            email = fbUser?.email ?: ""
        )
        if (fbUser != null && fbUser.displayName != name) {
            runCatching {
                fbUser.updateProfile(UserProfileChangeRequest.Builder().setDisplayName(name).build())
            }
        }
        setCurrentUser(user)
        syncCloudProfile(user)
        ConvoyRepository.restoreForCurrentUser()
        return user
    }

    /**
     * Account recovery / sign-in with Facebook on a NEW device. Signs into the existing
     * Firebase account (same UID) that was previously linked to this Facebook profile.
     */
    suspend fun signInWithFacebook(accessToken: String): Result<User> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase is not configured on this build"))
        return try {
            val credential = FacebookAuthProvider.getCredential(accessToken)
            val result = auth.signInWithCredential(credential).awaitAuth()
            val fbUser = result.user ?: throw IllegalStateException("Facebook sign-in returned no user")
            val cached = loadCachedProfile()?.takeIf { it.userId == fbUser.uid }
            val cloud = fetchCloudProfile(fbUser.uid)
            val cloudAvatar = cloud?.let { applyCloudAvatar(fbUser.uid, it.avatarBase64) }
            val base = mergeFirebaseUser(fbUser, cached)
            val user = base.copy(
                username = cloud?.username?.takeIf { it.isNotBlank() }
                    ?: fbUser.displayName?.takeIf { it.isNotBlank() }
                    ?: cached?.username?.takeIf { it.isNotBlank() }
                    ?: base.username,
                vehicleInfo = cloud?.vehicleInfo?.takeIf { it.isNotBlank() }
                    ?: cached?.vehicleInfo
                    ?: "",
                profileImage = cloudAvatar?.takeIf { it.isNotBlank() } ?: base.profileImage
            )
            setCurrentUser(user)
            ConvoyRepository.restoreForCurrentUser()
            Result.success(user)
        } catch (e: FirebaseAuthUserCollisionException) {
            Result.failure(IllegalStateException("This Facebook account is already linked to another CONVOY account."))
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Facebook sign-in failed", e))
        }
    }

    /**
     * Links Facebook to the CURRENT guest account. Uses linkWithCredential() so the
     * Firebase UID (and every convoy membership / location tied to it) is preserved.
     */
    suspend fun linkWithFacebook(accessToken: String): Result<User> {
        val auth = firebaseAuth
            ?: return Result.failure(IllegalStateException("Firebase is not configured on this build"))
        val fbUser = auth.currentUser
            ?: return Result.failure(IllegalStateException("No signed-in account to link"))
        return try {
            val credential = FacebookAuthProvider.getCredential(accessToken)
            fbUser.linkWithCredential(credential).awaitAuth()
            val refreshed = auth.currentUser ?: fbUser
            val current = _currentUser.value
            val merged = mergeFirebaseUser(refreshed, current).copy(
                username = current?.username?.takeIf { it.isNotBlank() } ?: "",
                vehicleInfo = current?.vehicleInfo ?: "",
                createdAt = current?.createdAt ?: System.currentTimeMillis()
            )
            setCurrentUser(merged)
            syncCloudProfile(merged)
            Result.success(merged)
        } catch (e: FirebaseAuthUserCollisionException) {
            Result.failure(
                IllegalStateException(
                    "This Facebook account is already linked to another CONVOY account. Sign out and use 'Continue with Facebook' to recover it."
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalStateException(e.message ?: "Could not link Facebook", e))
        }
    }

    // ---------------------------------------------------------------------
    // Profile
    // ---------------------------------------------------------------------

    /** Returns an error message when invalid, or null after applying the update. */
    fun updateProfile(username: String, vehicleInfo: String): String? {
        val current = _currentUser.value ?: return "Not signed in"
        ProfileRules.validate(username, vehicleInfo)?.let { return it }
        val name = ProfileRules.normalize(username)
        val updated = current.copy(
            username = name,
            vehicleInfo = ProfileRules.normalize(vehicleInfo)
        )
        if (updated != current) {
            setCurrentUser(updated)
            syncCloudProfile(updated)
            try {
                firebaseAuth?.currentUser?.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(name).build()
                )
            } catch (_: Exception) {
                // Offline / unconfigured: local profile is still saved.
            }
        }
        return null
    }

    // ---------------------------------------------------------------------
    // Profile photo
    // ---------------------------------------------------------------------

    /**
     * Copies + downscales a photo picked from the device gallery into app-private storage,
     * stores it on the profile and (when Firebase is configured) mirrors it to
     * `users/{uid}/avatarBase64` so it follows the account to a new device.
     */
    suspend fun updateAvatar(context: Context, uri: Uri): Result<User> {
        val current = _currentUser.value
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = withContext(Dispatchers.IO) {
            ProfileAvatarStore.saveFromUri(context.applicationContext, current.userId, uri)
        } ?: return Result.failure(
            IllegalStateException("Could not read the selected image. Please pick a different photo.")
        )
        val updated = current.copy(profileImage = path)
        setCurrentUser(updated)
        syncCloudProfile(updated)
        return Result.success(updated)
    }

    /** Removes the local avatar and the cloud copy. */
    suspend fun removeAvatar(context: Context): Result<User> {
        val current = _currentUser.value
            ?: return Result.failure(IllegalStateException("Not signed in"))
        val updated = current.copy(profileImage = "")
        setCurrentUser(updated)
        withContext(Dispatchers.IO) {
            ProfileAvatarStore.deleteFor(context.applicationContext, current.userId)
        }
        syncCloudProfile(updated)
        return Result.success(updated)
    }

    fun getCurrentUserId(): String = _currentUser.value?.userId ?: ""

    // ---------------------------------------------------------------------
    // Sign out / account deletion
    // ---------------------------------------------------------------------

    /**
     * Clears the on-device session and all in-memory state derived from it.
     * Returns true when a session was actually cleared.
     */
    @Synchronized
    fun signOut(): Boolean {
        val hadSession = _currentUser.value != null
        prefs?.edit()?.clear()?.apply()
        try {
            firebaseAuth?.signOut()
        } catch (_: Exception) {
            // Ignore: Firebase may not be configured.
        }
        _currentUser.value = null
        ConvoyRepository.reset()
        LocationRepository.clear()
        return hadSession
    }

    /**
     * Deletes the account and local data.
     *
     * Firebase accounts: first removes the user's Realtime Database footprint (memberships,
     * messages, reports, checkpoints, profile + avatar) and only then calls
     * FirebaseUser.delete(); if cleanup or deletion fails the account is kept and the error
     * is returned to the UI (e.g. Firebase requiring a recent login).
     */
    suspend fun deleteAccount(facebookAccessToken: String? = null): Result<Unit> {
        val auth = firebaseAuth
        val fbUser = try {
            auth?.currentUser
        } catch (_: Exception) {
            null
        }
        val userId = fbUser?.uid ?: _currentUser.value?.userId ?: ""

        if (fbUser != null) {
            // Linked accounts: refresh the login with Facebook first so GMS treats the session
            // as recent. Without this, cleanup could run before delete() fails with
            // FirebaseAuthRecentLoginRequiredException.
            val reauthToken = facebookAccessToken?.takeIf { it.isNotBlank() }
            if (reauthToken != null) {
                try {
                    fbUser.reauthenticate(FacebookAuthProvider.getCredential(reauthToken)).awaitAuth()
                } catch (e: Exception) {
                    return Result.failure(
                        IllegalStateException(e.message ?: "Could not verify your Facebook login. Please try again.", e)
                    )
                }
            }
            val db = firebaseDb
            if (db != null && userId.isNotBlank()) {
                val cleanup = AccountCleanup.deleteUserData(db, userId)
                if (cleanup.isFailure) return cleanup
            }
            try {
                fbUser.delete().awaitAuth()
            } catch (e: FirebaseAuthRecentLoginRequiredException) {
                val hint = if (fbUser.isAnonymous) {
                    "Please sign out, sign in again (linking Facebook first if this keeps happening), then delete your account."
                } else {
                    "For your security, please sign out and sign in with Facebook again before deleting your account."
                }
                return Result.failure(IllegalStateException(hint))
            } catch (e: Exception) {
                return Result.failure(IllegalStateException(e.message ?: "Could not delete account", e))
            }
        }
        appContext?.let { ctx ->
            if (userId.isNotBlank()) withContext(Dispatchers.IO) { ProfileAvatarStore.deleteFor(ctx, userId) }
        }
        prefs?.edit()?.clear()?.apply()
        try {
            auth?.signOut()
        } catch (_: Exception) {
        }
        _currentUser.value = null
        ConvoyRepository.reset()
        LocationRepository.clear()
        LocalDatabase.clearAll()
        return Result.success(Unit)
    }

    // ---------------------------------------------------------------------
    // Internal helpers
    // ---------------------------------------------------------------------

    private data class CloudProfile(
        val username: String = "",
        val vehicleInfo: String = "",
        val avatarBase64: String = ""
    )

    private suspend fun fetchCloudProfile(userId: String): CloudProfile? {
        val db = firebaseDb ?: return null
        return try {
            val snap = db.reference.child("users").child(userId).get().awaitAuth()
            CloudProfile(
                username = (snap.child("username").value as? String).orEmpty(),
                vehicleInfo = (snap.child("vehicleInfo").value as? String).orEmpty(),
                avatarBase64 = (snap.child("avatarBase64").value as? String).orEmpty()
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun applyCloudAvatar(userId: String, avatarBase64: String): String? {
        val ctx = appContext ?: return null
        if (userId.isBlank() || avatarBase64.isBlank()) return null
        return ProfileAvatarStore.saveBase64(ctx, userId, avatarBase64)
    }

    /**
     * Mirrors the profile to `users/{uid}` (non-blocking; no-op in local mode) so the
     * username, vehicle and avatar follow a Facebook-linked account to a new device.
     */
    private fun syncCloudProfile(user: User) {
        val db = firebaseDb ?: return
        val fbUid = firebaseAuth?.currentUser?.uid ?: return
        if (fbUid != user.userId || user.userId.isBlank()) return
        try {
            val updates = mutableMapOf<String, Any?>(
                "username" to user.username,
                "vehicleInfo" to user.vehicleInfo,
                "avatarBase64" to ProfileAvatarStore.encodeBase64(user.profileImage)
            )
            db.reference.child("users").child(user.userId).updateChildren(updates)
        } catch (_: Exception) {
            // Offline: local profile stays the source of truth and is retried on next edit.
        }
    }

    /** Fills missing profile fields (and the avatar on a new device) from RTDB after sign-in. */
    private fun hydrateFromCloudAsync(userId: String) {
        val db = firebaseDb ?: return
        try {
            db.reference.child("users").child(userId).get().addOnSuccessListener { snap ->
                val current = _currentUser.value ?: return@addOnSuccessListener
                if (current.userId != userId) return@addOnSuccessListener
                val cloudName = (snap.child("username").value as? String).orEmpty()
                val cloudVehicle = (snap.child("vehicleInfo").value as? String).orEmpty()
                val cloudAvatar = (snap.child("avatarBase64").value as? String).orEmpty()
                var avatarPath = current.profileImage
                if (avatarPath.isBlank() && cloudAvatar.isNotBlank()) {
                    avatarPath = applyCloudAvatar(userId, cloudAvatar) ?: ""
                }
                val updated = current.copy(
                    username = current.username.ifBlank { cloudName },
                    vehicleInfo = current.vehicleInfo.ifBlank { cloudVehicle },
                    profileImage = avatarPath
                )
                if (updated != current) setCurrentUser(updated)
            }
        } catch (_: Exception) {
        }
    }

    private fun setCurrentUser(user: User) {
        persist(user)
        _currentUser.value = user
    }

    private fun persist(user: User) {
        prefs?.edit()
            ?.putString(KEY_UID, user.userId)
            ?.putString(KEY_NAME, user.username)
            ?.putString(KEY_AVATAR, user.profileImage)
            ?.putString(KEY_VEHICLE, user.vehicleInfo)
            ?.putLong(KEY_CREATED, user.createdAt)
            ?.putBoolean(KEY_ANONYMOUS, user.isAnonymous)
            ?.putString(KEY_PROVIDERS, user.linkedProviders.joinToString(","))
            ?.putString(KEY_EMAIL, user.email)
            ?.apply()
    }

    private fun loadCachedProfile(): User? {
        val p = prefs ?: return null
        val uid = p.getString(KEY_UID, null) ?: return null
        if (uid.isBlank()) return null
        val providers = p.getString(KEY_PROVIDERS, "")
            ?.split(',')
            ?.map { it.trim() }
            ?.filter { it.isNotBlank() }
            ?: emptyList()
        return User(
            userId = uid,
            username = p.getString(KEY_NAME, "") ?: "",
            profileImage = p.getString(KEY_AVATAR, "") ?: "",
            vehicleInfo = p.getString(KEY_VEHICLE, "") ?: "",
            createdAt = p.getLong(KEY_CREATED, System.currentTimeMillis()),
            isAnonymous = p.getBoolean(KEY_ANONYMOUS, true),
            linkedProviders = providers,
            email = p.getString(KEY_EMAIL, "") ?: ""
        )
    }
}

internal suspend fun <T> Task<T>.awaitAuth(): T =
    suspendCancellableCoroutine { continuation ->
        addOnSuccessListener { result ->
            if (continuation.isActive) continuation.resume(result)
        }
        addOnFailureListener { error ->
            if (continuation.isActive) continuation.resumeWithException(error)
        }
    }
