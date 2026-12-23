package com.setgo.tank.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextTankTest {

    @Test
    fun encodeKeepsCoverReadableAndDecodes() {
        val cover = "周末有空吗？"
        val secret = "老地方见，带上硬盘。"
        val text = TextTank.encode(cover, secret, null)
        assertTrue(text.startsWith(cover))
        val r = TextTank.decode(text, null)
        assertEquals(secret, r.text)
    }

    @Test
    fun encryptedRoundTrip() {
        val secret = "这是一段需要密码才能读到的秘密".repeat(8)
        val text = TextTank.encode("普通封面文字", secret, "correct horse")
        val r = TextTank.decode(text, "correct horse")
        assertEquals(secret, r.text)
        assertTrue(r.encrypted)
        assertTrue(r.compressed)
    }

    @Test(expected = TextTank.TextException::class)
    fun wrongPasswordFails() {
        val text = TextTank.encode("cover", "secret", "abc")
        TextTank.decode(text, "xyz")
    }

    @Test(expected = TextTank.TextException::class)
    fun plainTextHasNoPayload() {
        TextTank.decode("就是一段普通聊天记录", null)
    }
}