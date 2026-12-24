package com.example.convoy

import android.app.Activity
import android.content.Context
import android.content.Intent
import com.facebook.CallbackManager
import com.facebook.FacebookCallback
import com.facebook.FacebookException
import com.facebook.FacebookSdk
import com.facebook.login.LoginManager
import com.facebook.login.LoginResult

/**
 * Thin wrapper around the Facebook Login SDK.
 *
 * Facebook is optional: it is only initialised when BOTH Firebase (google-services.json)
 * and Facebook (facebook.properties with app id + client token) are configured. Without
 * them the buttons stay hidden and the app works as a normal guest app.
 *
 * The returned access token is exchanged for a Firebase credential in
 * [com.example.convoy.repository.AuthRepository.linkWithFacebook] using
 * linkWithCredential() so the guest Firebase UID never changes.
 */
object FacebookAuthManager {
    private var callbackManager: CallbackManager? = null
    private var pending: ((Result<String>) -> Unit)? = null
    private var initialized = false

    val isConfigured: Boolean
        get() = BuildConfig.FIREBASE_CONFIGURED &&
            BuildConfig.FACEBOOK_CONFIGURED &&
            BuildConfig.FACEBOOK_APP_ID.isNotBlank()

    fun init(context: Context) {
        if (initialized || !isConfigured) return
        initialized = true
        try {
            FacebookSdk.setApplicationId(BuildConfig.FACEBOOK_APP_ID)
            FacebookSdk.sdkInitialize(context.applicationContext)
            FacebookSdk.setAutoLogAppEventsEnabled(false)
            FacebookSdk.setAdvertiserIDCollectionEnabled(false)
            val cm = CallbackManager.Factory.create()
            callbackManager = cm
            LoginManager.getInstance().registerCallback(cm, object : FacebookCallback<LoginResult> {
                override fun onSuccess(result: LoginResult) {
                    finish(Result.success(result.accessToken.token))
                }

                override fun onCancel() {
                    finish(Result.failure(IllegalStateException("Facebook login cancelled")))
                }

                override fun onError(error: FacebookException) {
                    finish(Result.failure(IllegalStateException(error.message ?: "Facebook login failed", error)))
                }
            })
        } catch (e: Exception) {
            initialized = false
            callbackManager = null
        }
    }

    /** Starts the Facebook login flow and returns the access token (or failure/cancel). */
    fun login(activity: Activity, onResult: (Result<String>) -> Unit) {
        if (!isConfigured || !initialized) {
            onResult(Result.failure(IllegalStateException("Facebook login is not configured in this build")))
            return
        }
        pending = onResult
        try {
            LoginManager.getInstance().logInWithReadPermissions(activity, listOf("public_profile", "email"))
        } catch (e: Exception) {
            finish(Result.failure(IllegalStateException(e.message ?: "Facebook login failed", e)))
        }
    }

    fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        callbackManager?.onActivityResult(requestCode, resultCode, data)
    }

    private fun finish(result: Result<String>) {
        val cb = pending
        pending = null
        cb?.invoke(result)
    }
}
