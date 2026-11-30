package com.example.faceflow.security

import com.example.faceflow.settings.SettingsStore
import com.example.faceflow.vision.FaceSignals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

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

        assertFalse(repository.currentConfig.enabled)
        assertFalse(repository.currentConfig.isRestrictingFaces)
        assertEquals(FaceAuthRepository.DEFAULT_THRESHOLD, repository.currentConfig.threshold, 0.001f)
        assertTrue(repository.currentConfig.profiles.isEmpty())
    }

    @Test
    fun `persists enrolled faces toggle and threshold across repository instances`() {
        val store = FakeSettingsStore()
        val repository = FaceAuthRepository(store)
        val ownerSignature = constantSignature(0.5f)
        val otherSignature = constantSignature(1.2f)

        val owner = repository.enroll("Ada; Lovelace | Jr", ownerSignature, createdAt = 100L)
        assertNotNull(owner)
        repository.enroll("Grace Hopper", otherSignature, createdAt = 200L)
        repository.setEnabled(true)
        repository.setThreshold(0.93f)

        val reloaded = FaceAuthRepository(store)
        val profiles = reloaded.currentConfig.profiles

        assertTrue(reloaded.currentConfig.enabled)
        assertTrue(reloaded.currentConfig.isRestrictingFaces)
        assertEquals(0.93f, reloaded.currentConfig.threshold, 0.001f)
        assertEquals(2, profiles.size)
        assertEquals("Ada; Lovelace | Jr", profiles[0].name)
        assertEquals(100L, profiles[0].createdAt)
        assertTrue(ownerSignature.contentEquals(profiles[0].signature))
        assertTrue(otherSignature.contentEquals(profiles[1].signature))

        assertTrue(reloaded.renameFace(owner!!.id, "Ada Lovelace"))
        assertFalse(reloaded.renameFace("missing-id", "Nobody"))
        assertFalse(reloaded.deleteFace("missing-id"))
        assertTrue(reloaded.deleteFace(profiles[1].id))

        val afterDeletion = FaceAuthRepository(store)
        assertEquals(1, afterDeletion.currentConfig.profiles.size)
        assertEquals("Ada Lovelace", afterDeletion.currentConfig.profiles[0].name)
    }

    @Test
    fun `sanitizes invalid persisted settings and rejects invalid enrollment`() {
        val store = FakeSettingsStore()
        store.putFloat("faceAuth.threshold", Float.NaN)
        store.putBoolean("faceAuth.enabled", true)
        store.putString("faceAuth.profiles", "broken|entry")

        val repository = FaceAuthRepository(store)

        assertEquals(FaceAuthRepository.DEFAULT_THRESHOLD, repository.currentConfig.threshold, 0.001f)
        assertFalse(repository.currentConfig.enabled)
        assertTrue(repository.currentConfig.profiles.isEmpty())
        assertEquals(null, repository.enroll("", constantSignature(0.5f)))
        assertEquals(null, repository.enroll("Owner", floatArrayOf(1f, 2f)))
    }

    @Test
    fun `gate authorizes enrolled signature after three frames and rejects a different face`() {
        val repository = FaceAuthRepository(FakeSettingsStore())
        val enrolled = constantSignature(0.5f)
        val different = constantSignature(1.2f)
        repository.enroll("Owner", enrolled)
        repository.setEnabled(true)

        val gate = FaceAuthGate(repository.currentConfig)
        fun frame(signature: FloatArray) = FaceSignals(faceFound = true, signature = signature)

        assertFalse(gate.isGestureAllowed(frame(enrolled.copyOf())))
        assertFalse(gate.isGestureAllowed(frame(enrolled.copyOf())))
        assertTrue(gate.isGestureAllowed(frame(enrolled.copyOf())))
        assertEquals(FaceAuthState.AUTHORIZED, gate.state)

        assertTrue(gate.isGestureAllowed(FaceSignals(faceFound = false)))

        assertFalse(gate.isGestureAllowed(frame(different)))
        assertFalse(gate.isGestureAllowed(frame(different)))
        assertFalse(gate.isGestureAllowed(frame(different)))
        assertEquals(FaceAuthState.UNAUTHORIZED, gate.state)
    }

    @Test
    fun `gate allows all frames when restriction is off`() {
        val gate = FaceAuthGate(FaceAuthConfig(enabled = false))

        assertTrue(gate.isGestureAllowed(FaceSignals(faceFound = true)))
        assertEquals(FaceAuthState.DISABLED, gate.state)
    }

    private fun constantSignature(value: Float): FloatArray = FloatArray(16) { value }
}
