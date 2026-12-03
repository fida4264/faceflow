package com.example.faceflow.security

import com.example.faceflow.gestures.Calibration
import com.example.faceflow.gestures.GestureCalibrationResult
import com.example.faceflow.settings.SettingsStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Base64
import java.util.UUID

/**
 * One locally stored, authorized person. [embedding] is the 16-dimensional
 * normalized geometry vector produced by [FaceSignatureExtractor]; no camera
 * frames or images are ever persisted.
 */
data class EnrolledFaceProfile(
    val id: String,
    val name: String,
    val embedding: FloatArray,
    val createdAt: Long,
    val calibration: GestureCalibrationResult? = null
) {
    /** Legacy name kept so older callers continue to read the same vector. */
    val signature: FloatArray
        get() = embedding

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is EnrolledFaceProfile) return false
        return id == other.id &&
            name == other.name &&
            embedding.contentEquals(other.embedding) &&
            createdAt == other.createdAt &&
            calibration == other.calibration
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + name.hashCode()
        result = 31 * result + embedding.contentHashCode()
        result = 31 * result + createdAt.hashCode()
        result = 31 * result + (calibration?.hashCode() ?: 0)
        return result
    }
}

/** Legacy type name kept for source compatibility. */
typealias FaceProfile = EnrolledFaceProfile

data class FaceAuthConfig(
    val faceAuthEnabled: Boolean = false,
    val threshold: Float = FaceAuthRepository.DEFAULT_THRESHOLD,
    val enrolledProfiles: List<EnrolledFaceProfile> = emptyList(),
    val adminFaceEnrolled: Boolean = false
) {
    val enabled: Boolean
        get() = faceAuthEnabled

    val profiles: List<EnrolledFaceProfile>
        get() = enrolledProfiles

    val isRestrictingFaces: Boolean
        get() = faceAuthEnabled && enrolledProfiles.isNotEmpty()
}

/**
 * Stores authorized-face profiles locally and keeps them across app restarts.
 * Every enrolled person is an independent profile, so Admin and any additional
 * users appear together in the Security screen and can be removed separately.
 */
class FaceAuthRepository(private val store: SettingsStore) {

    private val lock = Any()
    private val mutableConfig = MutableStateFlow(loadConfig())
    val config: StateFlow<FaceAuthConfig> = mutableConfig.asStateFlow()

    val currentConfig: FaceAuthConfig
        get() = mutableConfig.value

    val faceAuthEnabled: Boolean
        get() = mutableConfig.value.faceAuthEnabled

    val enrolledProfiles: List<EnrolledFaceProfile>
        get() = mutableConfig.value.enrolledProfiles

    val isRestrictingFaces: Boolean
        get() = mutableConfig.value.isRestrictingFaces

    fun setFaceAuthEnabled(enabled: Boolean) = setEnabled(enabled)

    fun setEnabled(enabled: Boolean) {
        update { it.copy(faceAuthEnabled = enabled) }
    }

    fun setAdminFaceEnrolled(enrolled: Boolean) {
        update { it.copy(adminFaceEnrolled = enrolled) }
    }

    fun setThreshold(value: Float) {
        update { it.copy(threshold = value) }
    }

    fun enroll(
        name: String,
        embedding: FloatArray,
        createdAt: Long = System.currentTimeMillis(),
        calibration: GestureCalibrationResult? = null
    ): EnrolledFaceProfile? {
        val trimmedName = name.trim()
        if (trimmedName.isEmpty() || !FaceSignatureExtractor.isValid(embedding)) return null

        val profile = EnrolledFaceProfile(
            id = UUID.randomUUID().toString(),
            name = trimmedName,
            embedding = embedding.copyOf(),
            createdAt = createdAt,
            calibration = calibration
        )
        update { config -> config.copy(enrolledProfiles = config.enrolledProfiles + profile) }
        return profile
    }

    /** Convenience alias that makes the saved value's meaning explicit at call sites. */
    fun enrollFace(
        name: String,
        embedding: FloatArray,
        createdAt: Long = System.currentTimeMillis(),
        calibration: GestureCalibrationResult? = null
    ): EnrolledFaceProfile? = enroll(name, embedding, createdAt, calibration)

    fun updateProfileCalibration(id: String, calibration: GestureCalibrationResult): Boolean {
        var updatedAny = false
        update { config ->
            config.copy(
                enrolledProfiles = config.enrolledProfiles.map { profile ->
                    if (profile.id == id) {
                        updatedAny = true
                        profile.copy(calibration = calibration)
                    } else {
                        profile
                    }
                }
            )
        }
        return updatedAny
    }

    fun renameFace(id: String, newName: String): Boolean {
        val trimmedName = newName.trim()
        if (trimmedName.isEmpty()) return false
        var renamed = false
        update { config ->
            config.copy(
                enrolledProfiles = config.enrolledProfiles.map { profile ->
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
        if (mutableConfig.value.enrolledProfiles.none { it.id == id }) return false
        update { config ->
            config.copy(enrolledProfiles = config.enrolledProfiles.filterNot { it.id == id })
        }
        return true
    }

    fun deleteEnrolledFace(id: String): Boolean = deleteFace(id)

    private fun update(transform: (FaceAuthConfig) -> FaceAuthConfig): FaceAuthConfig {
        synchronized(lock) {
            val updated = transform(mutableConfig.value).sanitized()
            persist(updated)
            mutableConfig.value = updated
            return updated
        }
    }

    private fun loadConfig(): FaceAuthConfig {
        val profiles = decodeProfiles(store.getString(KEY_PROFILES, ""))
        return FaceAuthConfig(
            faceAuthEnabled = store.getBoolean(KEY_ENABLED, false),
            threshold = store.getFloat(KEY_THRESHOLD, DEFAULT_THRESHOLD),
            enrolledProfiles = profiles,
            adminFaceEnrolled = store.getBoolean(KEY_ADMIN_ENROLLED, profiles.isNotEmpty())
        ).sanitized()
    }

    private fun persist(config: FaceAuthConfig) {
        store.putBoolean(KEY_ENABLED, config.faceAuthEnabled)
        store.putFloat(KEY_THRESHOLD, config.threshold)
        store.putString(KEY_PROFILES, encodeProfiles(config.enrolledProfiles))
        store.putBoolean(KEY_ADMIN_ENROLLED, config.adminFaceEnrolled)
    }

    private fun FaceAuthConfig.sanitized(): FaceAuthConfig = copy(
        // Enabling the feature without any enrolled face would be a fail-open
        // state, so it is always forced back off here.
        faceAuthEnabled = faceAuthEnabled && enrolledProfiles.isNotEmpty(),
        threshold = if (threshold.isFinite()) {
            threshold.coerceIn(MIN_THRESHOLD, MAX_THRESHOLD)
        } else {
            DEFAULT_THRESHOLD
        },
        enrolledProfiles = enrolledProfiles
            .filter { it.id.isNotBlank() && it.name.isNotBlank() }
            .filter { FaceSignatureExtractor.isValid(it.embedding) }
            .distinctBy { it.id }
            .map { it.copy(embedding = it.embedding.copyOf()) }
    )

    private fun encodeProfiles(profiles: List<EnrolledFaceProfile>): String =
        profiles.joinToString(PROFILE_SEPARATOR) { profile ->
            val encodedName = Base64.getEncoder()
                .encodeToString(profile.name.toByteArray(Charsets.UTF_8))
            val baseFields = mutableListOf(
                profile.id,
                encodedName,
                profile.createdAt.toString(),
                profile.embedding.joinToString(FEATURE_SEPARATOR) { it.toString() }
            )
            profile.calibration?.let { cal ->
                baseFields += listOf(
                    cal.neutralYaw,
                    cal.neutralPitch,
                    cal.neutralEyebrow,
                    cal.neutralGazeX,
                    cal.neutralGazeY,
                    cal.eyebrowThreshold,
                    cal.headYawThreshold,
                    cal.headPitchThreshold,
                    cal.gazeThreshold,
                    cal.maxGazeAwayX,
                    cal.maxGazeAwayY,
                    cal.calibratedMaxGazeX,
                    cal.calibratedMaxGazeY
                ).joinToString(FEATURE_SEPARATOR) { it.toString() }
            }
            baseFields.joinToString(FIELD_SEPARATOR)
        }

    private fun decodeProfiles(encoded: String): List<EnrolledFaceProfile> {
        if (encoded.isBlank()) return emptyList()
        return encoded.split(PROFILE_SEPARATOR).mapNotNull { entry ->
            val fields = entry.split(FIELD_SEPARATOR)
            if (fields.size != 4 && fields.size != 5) return@mapNotNull null
            val id = fields[0].trim()
            val name = runCatching {
                String(Base64.getDecoder().decode(fields[1]), Charsets.UTF_8)
            }.getOrNull()?.trim().orEmpty()
            val createdAt = fields[2].toLongOrNull() ?: return@mapNotNull null
            val embeddingValues = fields[3].split(FEATURE_SEPARATOR)
                .mapNotNull { it.toFloatOrNull() }
                .toFloatArray()
            if (id.isEmpty() || name.isEmpty() ||
                !FaceSignatureExtractor.isValid(embeddingValues)
            ) {
                return@mapNotNull null
            }
            val calibration = if (fields.size == 5) decodeCalibration(fields[4]) else null
            EnrolledFaceProfile(id, name, embeddingValues, createdAt, calibration)
        }
    }

    private fun decodeCalibration(encoded: String): GestureCalibrationResult? {
        val values = encoded.split(FEATURE_SEPARATOR).mapNotNull { it.toFloatOrNull() }
        if (values.size != CALIBRATION_FIELD_COUNT &&
            values.size != LEGACY_CALIBRATION_FIELD_COUNT
        ) return null
        if (values.any { !it.isFinite() }) return null
        return GestureCalibrationResult(
            neutralYaw = values[0].coerceIn(-45f, 45f),
            neutralPitch = values[1].coerceIn(-45f, 45f),
            neutralEyebrow = values[2].coerceIn(0f, 1f),
            neutralGazeX = Calibration.sanitizeNeutralGaze(values[3]),
            neutralGazeY = Calibration.sanitizeNeutralGaze(values[4]),
            eyebrowThreshold = values[5].coerceIn(0.38f, 0.48f),
            headYawThreshold = values[6].coerceIn(11f, 15f),
            headPitchThreshold = values[7].coerceIn(11f, 15f),
            gazeThreshold = Calibration.sanitizeGazeThreshold(values[8]),
            peakEyebrowDelta = 0f,
            peakLeftYawDelta = 0f,
            peakRightYawDelta = 0f,
            peakPitchDelta = 0f,
            peakGazeDelta = 0f,
            maxGazeAwayX = values.getOrNull(9) ?: 0f,
            maxGazeAwayY = values.getOrNull(10) ?: 0f,
            calibratedMaxGazeX = values.getOrNull(11)?.let {
                Calibration.sanitizeMaxGazeX(it)
            } ?: Calibration.DEFAULT_MAX_GAZE_X,
            calibratedMaxGazeY = values.getOrNull(12)?.let {
                Calibration.sanitizeMaxGazeY(it)
            } ?: Calibration.DEFAULT_MAX_GAZE_Y
        )
    }

    companion object {
        /** Strict enrolled-only gate: cosine similarity must never fall below this. */
        const val STRICT_MATCH_THRESHOLD = 0.80f
        const val DEFAULT_THRESHOLD = STRICT_MATCH_THRESHOLD
        const val MIN_THRESHOLD = STRICT_MATCH_THRESHOLD
        const val MAX_THRESHOLD = 0.99f

        /** A different face must persist this long before the session state locks. */
        const val UNKNOWN_FACE_RELOCK_MS = 400L

        @Deprecated("Strict gating uses UNKNOWN_FACE_RELOCK_MS")
        const val DIFFERENT_FACE_RELOCK_MS = UNKNOWN_FACE_RELOCK_MS

        @Deprecated("A missing face now locks immediately")
        const val FACE_ABSENT_RELOCK_MS = 0L

        private const val KEY_ENABLED = "faceAuth.enabled"
        private const val KEY_THRESHOLD = "faceAuth.threshold"
        private const val KEY_PROFILES = "faceAuth.profiles"
        private const val KEY_ADMIN_ENROLLED = "faceAuth.adminEnrolled"
        private const val FIELD_SEPARATOR = "|"
        private const val FEATURE_SEPARATOR = ","
        private const val PROFILE_SEPARATOR = ";"
        private const val CALIBRATION_FIELD_COUNT = 13
        private const val LEGACY_CALIBRATION_FIELD_COUNT = 9
    }
}
