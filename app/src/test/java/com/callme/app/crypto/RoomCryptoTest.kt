package com.callme.app.crypto

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RoomCryptoTest {

    @Test
    fun `deriveRoomId trims whitespace and distinguishes passphrases`() {
        val id1 = RoomCrypto.deriveRoomId("Dorm302")
        val id2 = RoomCrypto.deriveRoomId("  Dorm302  ")
        val id3 = RoomCrypto.deriveRoomId("Dorm303")

        assertEquals(24, id1.length)
        assertEquals(id1, id2)
        assertNotEquals(id1, id3)
    }

    @Test
    fun `encrypt and decrypt roundtrip works with utf8 and emoji`() {
        val key = RoomCrypto.deriveAesKey("铁子小队#2026")
        val message = "晚上吃火锅吗？🔥🍲"

        val encrypted1 = RoomCrypto.encrypt(message, key)
        val encrypted2 = RoomCrypto.encrypt(message, key)

        assertNotEquals(encrypted1, encrypted2) // Unique IV each time
        assertEquals(message, RoomCrypto.decrypt(encrypted1, key))
        assertEquals(message, RoomCrypto.decrypt(encrypted2, key))
    }

    @Test
    fun `decrypt fails cleanly with wrong key or tampered payload`() {
        val key1 = RoomCrypto.deriveAesKey("room-a")
        val key2 = RoomCrypto.deriveAesKey("room-b")

        val encrypted = RoomCrypto.encrypt("secret message", key1)
        assertNotNull(RoomCrypto.decrypt(encrypted, key1))
        assertNull(RoomCrypto.decrypt(encrypted, key2))
        assertNull(RoomCrypto.decrypt("not-valid-base64!!!", key1))
    }
}
