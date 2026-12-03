package com.example.faceflow

import android.content.Context
import com.example.faceflow.security.FaceAuthRepository
import com.example.faceflow.settings.PreferencesSettingsStore
import com.example.faceflow.settings.SettingsRepository

object AppContainer {

    @Volatile
    private var settingsRepository: SettingsRepository? = null

    @Volatile
    private var faceAuthRepository: FaceAuthRepository? = null

    fun settingsRepository(context: Context): SettingsRepository {
        settingsRepository?.let { return it }
        return synchronized(this) {
            settingsRepository ?: SettingsRepository(
                PreferencesSettingsStore(context.applicationContext),
                faceAuthRepository(context.applicationContext)
            ).also { settingsRepository = it }
        }
    }

    fun faceAuthRepository(context: Context): FaceAuthRepository {
        faceAuthRepository?.let { return it }
        return synchronized(this) {
            faceAuthRepository ?: FaceAuthRepository(
                PreferencesSettingsStore(
                    context.applicationContext,
                    FACE_AUTH_PREFERENCES_NAME
                )
            ).also { faceAuthRepository = it }
        }
    }

    private const val FACE_AUTH_PREFERENCES_NAME = "faceflow_face_auth"
}
