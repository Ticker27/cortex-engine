package com.vortexion.host.engine

import org.junit.Assert.assertEquals
import org.junit.Test

/** Contract mapping test: error names are published API (docs/contracts). */
class VortexErrorCodesTest {
    @Test
    fun namesMatchContractV1() {
        assertEquals("OK", VortexErrorCodes.name(0))
        assertEquals("INVALID_ARGUMENT", VortexErrorCodes.name(1))
        assertEquals("INVALID_STATE", VortexErrorCodes.name(2))
        assertEquals("NOT_FOUND", VortexErrorCodes.name(3))
        assertEquals("ALREADY_EXISTS", VortexErrorCodes.name(4))
        assertEquals("CAPACITY_EXCEEDED", VortexErrorCodes.name(5))
        assertEquals("VERSION_MISMATCH", VortexErrorCodes.name(6))
        assertEquals("INTERNAL", VortexErrorCodes.name(7))
        assertEquals("NOT_INITIALIZED", VortexErrorCodes.name(8))
        assertEquals("UNKNOWN(99)", VortexErrorCodes.name(99))
    }

    @Test
    fun protocolConstantsStayV1() {
        assertEquals(1, VortexProtocol.PROTOCOL_VERSION)
        assertEquals(1, VortexProtocol.API_VERSION)
        assertEquals(0b111, VortexProtocol.CAPABILITIES)
    }
}
