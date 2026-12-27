package com.vortexion.host.engine

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test for the 2026-12-27 device bug: object initialization must
 * never throw when the native library is absent. On the host JVM there is no
 * libvcore, so loadError must be captured instead of crashing the process.
 */
class NativeEngineTest {
    @Test
    fun initializationNeverThrowsWithoutLibrary() {
        // Touching the object triggers initialization; reaching this line at
        // all (and reading loadError) is the assertion that <clinit> survived.
        val error: String? = NativeEngine.loadError
        assertNotNull("host JVM has no libvcore.so, loadError must explain it", error)
        assertTrue(!NativeEngine.isLoaded)
    }
}
