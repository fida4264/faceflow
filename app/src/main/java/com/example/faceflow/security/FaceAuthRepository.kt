package com.example.faceflow.security

import com.example.faceflow.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Base64
import java.util.UUID

data class FaceProfile(
    val id: String,
    val name: String,
    val signature: FloatArray,
    val createdAt: Long
)

data class FaceAuthConfig(
    val enabled: Boolean = false,
    val threshold: Float = FaceAuthRepository.DEFAULT_THRESHOLD,
    val profiles: List<FaceProfile> = emptyList()
)

/**
 * Stores authorized-face profiles locally. Signatures are geometry ratios only;
 * no camera frames or images are persisted.
 */
class FaceAuthRepository(private val store: SettingsStore) {

    private val lock = Any()
    private val mutableConfig = MutableStateFlow(loadConfig())
    val config: StateFlow<FaceAuthConfig> = mutableConfig.asStateFlow()

    val currentConfig: FaceAuthConfig
        get() = mutableConfig.value

    val isRestrictingFaces: Boolean
        get() = mutableConfig.value.isRestrictingFaces

    fun setEnabled(enabled: Boolean) {
        update { it.copy(enabled = enabled) }
    }

    fun setThreshold(value: Float) {
        update { it.copy(threshold = value) }
    }

    fun enroll(
        name: String,
        signature: FloatArray,
        createdAt: Long = System.currentTimeMillis()
    ): FaceProfile? {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || !FaceSignatureExtractor.isValid(signature)) return null

        val profile = FaceProfile(
            id = UUID.randomUUID().toString(),
            name = trimmedName,
            signature = signature.copyOf(),
            createdAt = createdAt
        )
        update { config -> config.copy(profiles = config.profiles + profile) }
        return profile
    }

    fun renameFace(id: String, newName: String): Boolean {
        val trimmedName = newName.trim()
        if (trimmedName.isEmpty()) return false
        var renamed = false
        update { config ->
            config.copy(
                profiles = config.profiles.map { profile ->
                    if (profile.id == id) {
                        renamed = true
                        profile.copy(name = trimmedName)
                    } else {
                        profile
                    }
                }
            )
        }
        return renamed
    }

    fun deleteFace(id: String): Boolean {
        val profiles = mutableConfig.value.profiles
        if (profiles.none { it.id == id }) return false
        update { config -> config.copy(profiles = config.profiles.filterNot { it.id == id }) }
        return true
    }

    private fun update(transform: (FaceAuthConfig) -> FaceAuthConfig): FaceAuthConfig {
        synchronized(lock) {
            val updated = transform(mutableConfig.value).sanitized()
            persist(updated)
            mutableConfig.value = updated
            return updated
        }
    }

    private fun loadConfig(): FaceAuthConfig {
        return FaceAuthConfig(
            enabled = store.getBoolean(KEY_ENABLED, false),
            threshold = store.getFloat(KEY_THRESHOLD, DEFAULT_THRESHOLD),
            profiles = decodeProfiles(store.getString(KEY_PROFILES, ""))
        ).sanitized()
    }

    private fun persist(config: FaceAuthConfig) {
        store.putBoolean(KEY_ENABLED, config.enabled)
        store.putFloat(KEY_THRESHOLD, config.threshold)
        store.putString(KEY_PROFILES, encodeProfiles(config.profiles))
    }

    private fun FaceAuthConfig.sanitized(): FaceAuthConfig = copy(
        enabled = enabled && profiles.isNotEmpty(),
        threshold = if (threshold.isFinite()) {
            threshold.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)
        } else {
            DEFAULT_THRESHOLD
        },
        profiles = profiles
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .filter { FaceSignatureExtractor.isValid(it.signature) }
            .distinctBy { it.id }
            .map { it.copy(signature = it.signature.copyOf()) }
    )

    private fun encodeProfiles(profiles: List<FaceProfile>): String =
        profiles.joinToString(PROFILE_SEPARATOR) { profile ->
            val encodedName = Base64.getEncoder()
                .encodeToString(profile.name.toByteArray(Charsets.UTF_8))
            listOf(
                profile.id,
                encodedName,
                profile.createdAt.toString(),
                profile.signature.joinToString(FEATURE_SEPARATOR) { it.toString() }
            ).joinToString(FIELD_SEPARATOR)
        }

    private fun decodeProfiles(encoded: String): List<FaceProfile> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(PROFILE_SEPARATOR).mapNotNull { entry ->
            val fields = entry.split(FIELD_SEPARATOR)
            if (fields.size != 4) return@mapNotNull null
            val id = fields[0].trim()
            val name = runCatching {
                String(Base64.getDecoder().decode(fields[1]), Charsets.UTF_8)
            }.getOrNull()?.trim().orEmpty()
            val createdAt = fields[2].toLongOrNull() ?: return@mapNotNull null
            val signatureValues = fields[3].split(FEATURE_SEPARATOR)
                .mapNotNull { it.toFloatOrNull() }
                .toFloatArray()
            if (id.isEmpty() || name.isEmpty() ||
                !FaceSignatureExtractor.isValid(signatureValues)
            ) {
                return@mapNotNull null
            }
            FaceProfile(id, name, signatureValues, createdAt)
        }
    }

    companion object {
        const val DEFAULT_THRESHOLD = 0.88f
        const val MIN_THRESHOLD = 0.50f
        const val MAX_THRESHOLD = 0.99f

        private const val KEY_ENABLED = "faceAuth.enabled"
        private const val KEY_THRESHOLD = "faceAuth.threshold"
        private const val KEY_PROFILES = "faceAuth.profiles"
        private const val FIELD_SEPARATOR = "|"
        private const val FEATURE_SEPARATOR = ","
        private const val PROFILE_SEPARATOR = ";"
    }
}

val FaceAuthConfig.isRestrictingFaces: Boolean
    get() = enabled && profiles.isNotEmpty()
