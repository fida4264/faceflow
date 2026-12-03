package com.example.faceflow.security

import com.example.faceflow.gestures.GestureCalibrationResult
import com.example.faceflow.settings.SettingsStore
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sqrt

class FaceAuthRepositoryTest {

    private class FakeSettingsStore : SettingsStore {
        val values = mutableMapOf<String, Any>()

        override fun getBoolean(key: String, defaultValue: Boolean): Boolean =
            values[key] as? Boolean ?: defaultValue

        override fun getFloat(key: String, defaultValue: Float): Float =
            values[key] as? Float ?: defaultValue

        override fun getLong(key: String, defaultValue: Long): Long =
            values[key] as? Long ?: defaultValue

        override fun getString(key: String, defaultValue: String): String =
            values[key] as? String ?: defaultValue

        override fun putBoolean(key: String, value: Boolean) {
            values[key] = value
        }

        override fun putFloat(key: String, value: Float) {
            values[key] = value
        }

        override fun putLong(key: String, value: Long) {
            values[key] = value
        }

        override fun putString(key: String, value: String) {
            values[key] = value
        }

        override fun clear() {
            values.clear()
        }
    }

    @Test
    fun `starts with authentication disabled and no profiles`() {
        val repository = FaceAuthRepository(FakeSettingsStore())
        val config = repository.currentConfig

        assertFalse(config.faceAuthEnabled)
        assertFalse(config.adminFaceEnrolled)
        assertFalse(config.isRestrictingFaces)
        assertEquals(FaceAuthRepository.DEFAULT_THRESHOLD, config.threshold, 0.001f)
        assertTrue(config.enrolledProfiles.isEmpty())
        assertTrue(repository.enrolledProfiles.isEmpty())
    }

    @Test
    fun `persists admin flag and per-profile gesture calibration`() {
        val store = FakeSettingsStore()
        val repository = FaceAuthRepository(store)
        val cal = GestureCalibrationResult(
            neutralYaw = 1.5f,
            neutralPitch = -3f,
            neutralEyebrow = 0.08f,
            neutralGazeX = 0.03f,
            neutralGazeY = 0.02f,
            eyebrowThreshold = 0.36f,
            headYawThreshold = 11f,
            headPitchThreshold = 10f,
            gazeThreshold = 0.15f,
            peakEyebrowDelta = 0.6f,
            peakLeftYawDelta = 18f,
            peakRightYawDelta = 19f,
            peakPitchDelta = 17f,
            peakGazeDelta = 0.25f
        )

        val admin = repository.enrollFace(
            name = "Admin",
            embedding = vectorWithCosine(1f),
            createdAt = 100L,
            calibration = cal
        )
        assertNotNull(admin)
        repository.setFaceAuthEnabled(true)
        repository.setAdminFaceEnrolled(true)

        val reloaded = FaceAuthRepository(store)
        assertTrue(reloaded.currentConfig.adminFaceEnrolled)
        assertTrue(reloaded.currentConfig.faceAuthEnabled)
        val reloadedCal = reloaded.currentConfig.enrolledProfiles[0].calibration
        assertNotNull(reloadedCal)
        assertEquals(0.38f, reloadedCal!!.eyebrowThreshold, 0.001f)
        assertEquals(11f, reloadedCal.headYawThreshold, 0.001f)
        assertEquals(0.11f, reloadedCal.gazeThreshold, 0.001f)
        assertEquals(0.03f, reloadedCal.neutralGazeX, 0.001f)
    }

    @Test
    fun `persists every enrolled face and rename delete operations`() {
        val store = FakeSettingsStore()
        val repository = FaceAuthRepository(store)
        val ownerEmbedding = vectorWithCosine(1f)
        val otherEmbedding = vectorWithCosine(0.5f)

        val owner = repository.enroll("Ada; Lovelace | Jr", ownerEmbedding, createdAt = 100L)
        assertNotNull(owner)
        assertNotNull(repository.enroll("Grace Hopper", otherEmbedding, createdAt = 200L))
        repository.setFaceAuthEnabled(true)
        repository.setThreshold(0.93f)

        val reloaded = FaceAuthRepository(store)
        val profiles = reloaded.currentConfig.enrolledProfiles

        assertTrue(reloaded.currentConfig.faceAuthEnabled)
        assertTrue(reloaded.currentConfig.isRestrictingFaces)
        assertEquals(0.93f, reloaded.currentConfig.threshold, 0.001f)
        assertEquals(2, profiles.size)
        assertEquals("Ada; Lovelace | Jr", profiles[0].name)
        assertEquals(100L, profiles[0].createdAt)
        assertTrue(ownerEmbedding.contentEquals(profiles[0].embedding))
        assertTrue(otherEmbedding.contentEquals(profiles[1].embedding))

        assertTrue(reloaded.renameFace(owner!!.id, "Ada Lovelace"))
        assertFalse(reloaded.renameFace("missing-id", "Nobody"))
        assertFalse(reloaded.deleteEnrolledFace("missing-id"))
        assertTrue(reloaded.deleteEnrolledFace(profiles[1].id))

        val afterDeletion = FaceAuthRepository(store)
        assertEquals(1, afterDeletion.currentConfig.enrolledProfiles.size)
        assertEquals("Ada Lovelace", afterDeletion.currentConfig.enrolledProfiles[0].name)
    }

    @Test
    fun `sanitizes invalid persisted settings and rejects invalid enrollment`() {
        val store = FakeSettingsStore()
        store.putFloat("faceAuth.threshold", Float.NaN)
        store.putBoolean("faceAuth.enabled", true)
        store.putString("faceAuth.profiles", "broken|entry")

        val repository = FaceAuthRepository(store)

        assertEquals(FaceAuthRepository.DEFAULT_THRESHOLD, repository.currentConfig.threshold, 0.001f)
        assertFalse(repository.currentConfig.faceAuthEnabled)
        assertTrue(repository.currentConfig.enrolledProfiles.isEmpty())
        assertNull(repository.enroll("", vectorWithCosine(1f)))
        assertNull(repository.enroll("Owner", floatArrayOf(1f, 2f)))
    }

    @Test
    fun `gate authorizes a matching enrolled face immediately`() {
        val repository = FaceAuthRepository(FakeSettingsStore())
        val owner = vectorWithCosine(1f)
        val friend = vectorWithCosine(0.9f)
        repository.enroll("Owner", owner)
        repository.enroll("Friend", friend)
        repository.setFaceAuthEnabled(true)

        val gate = FaceAuthGate(repository.currentConfig)

        assertTrue(gate.isGestureAllowed(frame(owner, 0L)))
        assertEquals(FaceAuthState.AUTHORIZED, gate.state)
        assertEquals("Owner", gate.matchedProfile?.name)

        assertTrue(gate.isGestureAllowed(frame(friend, 100L)))
        assertEquals("Friend", gate.matchedProfile?.name)
    }

    @Test
    fun `gate enforces cosine similarity of at least 0_80`() {
        val repository = FaceAuthRepository(FakeSettingsStore())
        val enrolled = vectorWithCosine(1f)
        repository.enroll("Owner", enrolled)
        repository.setFaceAuthEnabled(true)

        val gate = FaceAuthGate(repository.currentConfig)

        assertTrue(gate.isGestureAllowed(frame(vectorWithCosine(0.81f), 0L)))
        assertEquals(FaceAuthState.AUTHORIZED, gate.state)

        // Immediately blocks frames below 0.80f, and relocks state after > 400 ms.
        assertFalse(gate.isGestureAllowed(frame(vectorWithCosine(0.79f), 100L)))
        assertFalse(gate.isGestureAllowed(frame(vectorWithCosine(0.79f), 501L)))
        assertEquals(FaceAuthState.UNAUTHORIZED, gate.state)
    }

    @Test
    fun `gate fails closed when faceAuthEnabled is true with no enrolled profiles`() {
        val gate = FaceAuthGate(
            FaceAuthConfig(
                faceAuthEnabled = true,
                enrolledProfiles = emptyList()
            )
        )

        assertEquals(FaceAuthState.UNAUTHORIZED, gate.state)
        assertFalse(gate.isGestureAllowed(frame(vectorWithCosine(1f), 0L)))
        assertEquals(FaceAuthState.UNAUTHORIZED, gate.state)
    }

    @Test
    fun `deleting all profiles disables face auth across persistence`() {
        val store = FakeSettingsStore()
        val repository = FaceAuthRepository(store)
        val admin = repository.enroll("Admin", vectorWithCosine(1f), createdAt = 100L)!!
        val guest = repository.enroll("Guest", vectorWithCosine(0.5f), createdAt = 200L)!!
        repository.setFaceAuthEnabled(true)

        assertTrue(repository.deleteFace(guest.id))
        assertTrue(repository.faceAuthEnabled)
        assertEquals(listOf(admin.id), repository.enrolledProfiles.map { it.id })

        assertTrue(repository.deleteFace(admin.id))
        assertFalse(repository.faceAuthEnabled)
        assertTrue(repository.enrolledProfiles.isEmpty())

        val reloaded = FaceAuthRepository(store)
        assertFalse(reloaded.faceAuthEnabled)
        assertTrue(reloaded.enrolledProfiles.isEmpty())
    }

    @Test
    fun `unrecognized face blocks every frame and locks after 400 ms`() {
        val repository = FaceAuthRepository(FakeSettingsStore())
        val owner = vectorWithCosine(1f)
        val stranger = vectorWithCosine(0.2f)
        repository.enroll("Owner", owner)
        repository.setFaceAuthEnabled(true)

        val gate = FaceAuthGate(repository.currentConfig)
        assertTrue(gate.isGestureAllowed(frame(owner, 0L)))
        assertEquals(FaceAuthState.AUTHORIZED, gate.state)

        assertFalse(gate.isGestureAllowed(frame(stranger, 100L)))
        assertFalse(gate.isGestureAllowed(frame(stranger, 300L)))
        assertEquals(
            "Gesture must be blocked even during the short state debounce",
            FaceAuthState.AUTHORIZED,
            gate.state
        )
        assertNull(gate.matchedProfile)

        assertFalse(gate.isGestureAllowed(frame(stranger, 500L)))
        assertEquals(FaceAuthState.UNAUTHORIZED, gate.state)
    }

    @Test
    fun `missing face locks immediately`() {
        val repository = FaceAuthRepository(FakeSettingsStore())
        val owner = vectorWithCosine(1f)
        repository.enroll("Owner", owner)
        repository.setFaceAuthEnabled(true)

        val gate = FaceAuthGate(repository.currentConfig)
        assertTrue(gate.isGestureAllowed(frame(owner, 0L)))

        assertFalse(
            gate.isGestureAllowed(FaceSignals(faceFound = false, timestampMs = 100L))
        )
        assertEquals(FaceAuthState.UNAUTHORIZED, gate.state)
        assertNull(gate.matchedProfile)
    }

    @Test
    fun `gate allows all frames when restriction is off`() {
        val gate = FaceAuthGate(FaceAuthConfig(faceAuthEnabled = false))

        assertTrue(gate.isGestureAllowed(FaceSignals(faceFound = true)))
        assertEquals(FaceAuthState.DISABLED, gate.state)
    }

    private fun frame(embedding: FloatArray, timestampMs: Long) = FaceSignals(
        faceFound = true,
        signature = embedding,
        timestampMs = timestampMs
    )

    /** Unit vector whose cosine similarity with [1, 0, 0, ...] is [cosine]. */
    private fun vectorWithCosine(cosine: Float): FloatArray {
        val perpendicular = sqrt((1f - cosine * cosine).coerceAtLeast(0f))
        return floatArrayOf(cosine, perpendicular) + FloatArray(14)
    }
}
