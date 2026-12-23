package com.setgo.tank.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SuiteCryptoTest {

    @Test
    fun packCompressesAndRoundTripsPlain() {
        val data = "hello hello hello hello hello".repeat(200).toByteArray()
        val packed = SuiteCrypto.pack(data, null)
        assertTrue((packed.flags and SuiteCrypto.FLAG_COMPRESSED) != 0)
        assertTrue(packed.payload.size < data.size)
        assertArrayEquals(data, SuiteCrypto.unpack(packed.payload, packed.flags, packed.extra, null))
    }

    @Test
    fun packEncryptsAndRoundTrips() {
        val data = ByteArray(4096) { (it % 251).toByte() }
        val packed = SuiteCrypto.pack(data, "p@ssw0rd")
        assertTrue((packed.flags and SuiteCrypto.FLAG_ENCRYPTED) != 0)
        assertTrue((packed.flags and SuiteCrypto.FLAG_AEAD) != 0)
        assertNotEquals(data.size, packed.payload.size)
        assertArrayEquals(data, SuiteCrypto.unpack(packed.payload, packed.flags, packed.extra, "p@ssw0rd"))
    }

    @Test(expected = SuiteCrypto.WrongPassword::class)
    fun wrongPasswordFails() {
        val packed = SuiteCrypto.pack("secret secret secret".toByteArray(), "right")
        SuiteCrypto.unpack(packed.payload, packed.flags, packed.extra, "wrong")
    }

    @Test
    fun legacyUncompressedFormatStillWorks() {
        val data = "legacy".toByteArray()
        val packed = SuiteCrypto.pack(data, null, compress = false)
        assertEquals(0, packed.flags)
        assertArrayEquals(data, SuiteCrypto.unpack(packed.payload, packed.flags, packed.extra, null))
    }

    @Test
    fun estimateMatchesActualForCompressibleText() {
        val data = "StegoTank StegoTank StegoTank".repeat(300).toByteArray()
        val estimated = SuiteCrypto.estimatePackedSize(data, encrypted = false)
        val actual = 8 + SuiteCrypto.pack(data, null).payload.size
        assertEquals(actual, estimated)
    }
}