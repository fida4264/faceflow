package com.example.faceflow

import android.content.Context
import com.example.faceflow.settings.PreferencesSettingsStore
import com.example.faceflow.settings.SettingsRepository

object AppContainer {

    @Volatile
    private var settingsRepository: SettingsRepository? = null

    fun settingsRepository(context: Context): SettingsRepository {
        settingsRepository?.let { return it }
        return synchronized(this) {
            settingsRepository ?: SettingsRepository(
                PreferencesSettingsStore(context.applicationContext)
            ).also { settingsRepository = it }
        }
    }
}
