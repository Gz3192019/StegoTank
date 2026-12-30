package com.setgo.tank.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.CRC32
import java.util.zip.Deflater

/**
 * 图夹核心协议回归：payload 打包/解析、PRO 加密、PNG 通道嵌入/提取与结构检测。
 * 纯 JVM 测试（不依赖 Android Bitmap）。
 */
class TujiaTankTest {

    @Test
    fun payloadRoundTripsMultipleFiles() {
        val files = listOf(
            TujiaTank.TujiaFile("hello.txt", "你好，图夹".toByteArray(Charsets.UTF_8)),
            TujiaTank.TujiaFile("empty.bin", ByteArray(0)),
            TujiaTank.TujiaFile("data.bin", ByteArray(1024) { (it % 251).toByte() })
        )
        val parsed = TujiaTank.parsePayload(TujiaTank.buildPayload(files))
        assertEquals(files.size, parsed.size)
        for (i in files.indices) {
            assertEquals(files[i].name, parsed[i].name)
            assertArrayEquals(files[i].data, parsed[i].data)
        }
    }

    @Test(expected = TujiaTank.TujiaException::class)
    fun parsePayloadRejectsTruncatedData() {
        val full = TujiaTank.buildPayload(listOf(TujiaTank.TujiaFile("a.txt", "abcdef".toByteArray())))
        TujiaTank.parsePayload(full.copyOfRange(0, full.size - 3))
    }

    @Test
    fun encryptDecryptRoundTripsAndWrongPasswordFails() {
        val payload = TujiaTank.buildPayload(listOf(TujiaTank.TujiaFile("secret.txt", "图夹加密测试".toByteArray(Charsets.UTF_8))))
        val blob = TujiaTank.encryptPayload(payload, "p@ss-中文")
        assertArrayEquals(payload, TujiaTank.decryptPayload(blob, "p@ss-中文"))
        try {
            TujiaTank.decryptPayload(blob, "wrong")
            throw AssertionError("wrong password should fail")
        } catch (e: TujiaTank.TujiaException) {
            assertTrue(e.message.orEmpty().contains("密码错误"))
        }
    }

    @Test
    fun pngEmbedExtractWithoutPassword() {
        val cover = make1x1Png()
        val files = listOf(TujiaTank.TujiaFile("note.txt", "藏在像素后面的文字".toByteArray(Charsets.UTF_8)))
        val stego = TujiaTank.embed(cover, files, null)
        assertTrue(TujiaTank.isPng(stego))
        assertTrue(stego.size > cover.size)

        val out = TujiaTank.extract(stego, null)
        assertEquals(1, out.size)
        assertEquals("note.txt", out[0].name)
        assertArrayEquals(files[0].data, out[0].data)

        val hit = TujiaTank.inspectContainer(stego)
        assertNotNull(hit)
        assertEquals(TujiaTank.ContainerHit.Kind.PNG_IDAT, hit!!.kind)
        assertTrue(hit.detail.contains("iTXt"))
    }

    @Test
    fun pngEmbedExtractWithPassword() {
        val cover = make1x1Png()
        val files = listOf(TujiaTank.TujiaFile("secret.bin", ByteArray(256) { (it * 7).toByte() }))
        val stego = TujiaTank.embed(cover, files, "right-pw")
        val out = TujiaTank.extract(stego, "right-pw")
        assertEquals(1, out.size)
        assertArrayEquals(files[0].data, out[0].data)
        try {
            TujiaTank.extract(stego, "wrong-pw")
            throw AssertionError("wrong password should fail")
        } catch (e: TujiaTank.TujiaException) {
            assertTrue(e.message.orEmpty().contains("密码错误") || e.message.orEmpty().contains("损坏"))
        }
    }

    @Test
    fun plainCoverHasNoContainerAndUnsupportedCoverRejected() {
        val cover = make1x1Png()
        assertEquals(null, TujiaTank.inspectContainer(cover))
        try {
            TujiaTank.embed("not-an-image".toByteArray(), listOf(TujiaTank.TujiaFile("a.txt", byteArrayOf(1))), null)
            throw AssertionError("non PNG/GIF cover should fail")
        } catch (e: TujiaTank.TujiaException) {
            assertTrue(e.message.orEmpty().contains("PNG"))
        }
    }

    /** 手工构造 1×1 RGBA 8bit 非隔行 PNG（含合法 CRC），不依赖 Android。 */
    private fun make1x1Png(): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A))
        val ihdr = ByteArrayOutputStream().apply {
            writeBe32(1)
            writeBe32(1)
            write(8)      // bit depth
            write(6)      // color type RGBA
            write(0)      // compression
            write(0)      // filter
            write(0)      // interlace
        }.toByteArray()
        writeChunk(out, "IHDR", ihdr)
        val raw = byteArrayOf(0, 0xFF.toByte(), 0, 0, 0xFF.toByte())
        val deflater = Deflater()
        deflater.setInput(raw)
        deflater.finish()
        val buf = ByteArray(64)
        val n = deflater.deflate(buf)
        deflater.end()
        writeChunk(out, "IDAT", buf.copyOf(n))
        writeChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun ByteArrayOutputStream.writeBe32(v: Int) {
        write(v ushr 24); write(v ushr 16); write(v ushr 8); write(v)
    }

    private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val t = type.toByteArray(Charsets.US_ASCII)
        val len = ByteArray(4)
        len[0] = (data.size ushr 24).toByte(); len[1] = (data.size ushr 16).toByte()
        len[2] = (data.size ushr 8).toByte(); len[3] = data.size.toByte()
        out.write(len); out.write(t); out.write(data)
        val crc = CRC32()
        crc.update(t); crc.update(data)
        val c = crc.value.toInt()
        out.write(byteArrayOf((c ushr 24).toByte(), (c ushr 16).toByte(), (c ushr 8).toByte(), c.toByte()))
    }
}