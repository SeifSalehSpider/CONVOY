package com.example.convoy

import android.app.Application
import android.preference.PreferenceManager
import com.example.convoy.repository.AuthRepository
import com.example.convoy.repository.ConvoyRepository
import com.example.convoy.ui.screens.MAP_USER_AGENT
import org.osmdroid.config.Configuration as OsmdroidConfiguration

class ConvoyApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Restore the persisted guest/Firebase session before any UI reads it.
        AuthRepository.init(this)
        // Local convoy storage (and Firebase if configured) + restore last active convoy.
        ConvoyRepository.init(this)
        ConvoyRepository.restoreForCurrentUser()

        // osmdroid requires a clear, app-specific User-Agent (tile server policy).
        OsmdroidConfiguration.getInstance().apply {
            load(this@ConvoyApplication, PreferenceManager.getDefaultSharedPreferences(this@ConvoyApplication))
            userAgentValue = MAP_USER_AGENT
        }
    }
}
