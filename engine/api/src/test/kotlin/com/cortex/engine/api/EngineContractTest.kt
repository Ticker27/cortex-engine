package com.cortex.engine.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EngineContractTest {

    @Test
    fun `every payload key is namespaced`() {
        val keys = listOf(
            EngineContract.KEY_CONTRACT_VERSION,
            EngineContract.KEY_CLIENT_CONFIG,
            EngineContract.KEY_CLIENT_BINDER,
            EngineContract.KEY_SERVICE_NAME,
            EngineContract.KEY_SERVICE_BINDER,
            EngineContract.KEY_RESULT_CODE,
            EngineContract.KEY_SLOT_ID,
            EngineContract.KEY_SLOT_PACKAGE,
            EngineContract.KEY_SLOT_STATE,
            EngineContract.KEY_SLOT_STATES,
            EngineContract.KEY_SLOT_RESULT,
            EngineContract.KEY_SLOT_TOKEN,
        )
        for (key in keys) {
            assertTrue("$key must be namespaced", key.startsWith("engine."))
        }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test
    fun `result codes are distinct`() {
        val codes = listOf(
            EngineContract.RESULT_OK,
            EngineContract.RESULT_VERSION_MISMATCH,
            EngineContract.RESULT_SERVICE_NOT_FOUND,
            EngineContract.RESULT_BAD_REQUEST,
            EngineContract.RESULT_SLOT_BUSY,
            EngineContract.RESULT_SLOT_INVALID,
            EngineContract.RESULT_SLOT_NOT_OWNER,
            EngineContract.RESULT_FORBIDDEN,
        )
        assertEquals(codes.size, codes.toSet().size)
        assertEquals(0, EngineContract.RESULT_OK)
    }

    @Test
    fun `transaction codes do not collide`() {
        val codes = listOf(
            EngineContract.CODE_SLOT_ACQUIRE,
            EngineContract.CODE_SLOT_RELEASE,
            EngineContract.CODE_SLOT_STOP,
            EngineContract.CODE_SLOT_LIST,
        )
        assertEquals(codes.size, codes.toSet().size)
    }

    @Test
    fun `proxy authority is namespaced by the host package`() {
        assertEquals("com.host.proxy_provider_2", EngineContract.proxyAuthority("com.host", 2))
        assertTrue(EngineContract.proxyAuthority("com.host", 0).endsWith("0"))
    }

    @Test
    fun `service names are unique`() {
        assertEquals(EngineServices.ALL.size, EngineServices.ALL.toSet().size)
        assertTrue(EngineServices.ALL.contains(EngineServices.SLOT_MANAGER))
    }

    @Test
    fun `contract version is at least four`() {
        // v4 introduced the slot bearer token; a lower value would let an old
        // client attach without one.
        assertTrue(EngineContract.VERSION >= 4)
    }
}
