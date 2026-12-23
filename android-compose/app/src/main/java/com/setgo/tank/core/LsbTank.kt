package com.setgo.tank.core

import android.graphics.Bitmap
import java.io.ByteArrayOutputStream

/**
 * LSB 隐写引擎（借鉴 RobinDavid/LSB-Steganography 与 aagarwal1012/Image-Steganography-Library-Android）。
 *
 * - 载体：PNG 无损位图（ARGB_8888），只写 RGB 三通道，每通道低 2 位（共 6 bit/像素）
 * - 数据头：2B 魔数 "ST" | 1B 类型(0=文本,1=文件) | 1B 标志 | 4B 载荷长度(大端) | extra(仅加密)
 *   - 标志 bit0=加密；bit1=AEAD v2（v1.0.31 起新写入默认）：extra = salt(16)+nonce(12)，AES-256-GCM（PBKDF2 120k）
 *   - 旧图（bit0=1 且 bit1=0）：extra = IV(16)，沿用 SHA-256→AES-128-CBC，可正常解密
 * - 提取：按头读取，魔数不符或密码错误时抛出友好异常
 */
object LsbTank {

    /** 数据类型：文本（UTF-8）/ 任意文件（二进制） */
    const val TYPE_TEXT = 0
    const val TYPE_FILE = 1

    class LsbException(message: String) : Exception(message)

    /** 可用容量（字节）：6 bit/像素 */
    fun capacityOf(pixelCount: Int): Int = pixelCount * 3 * 2 / 8

    /** 新写入后的总字节数（公共头 + 加密 extra + 密文/标签 + 数据），用于容量条预估。 */
    fun encodedSizeOf(dataSize: Int, encrypted: Boolean): Int = SuiteCrypto.totalSize(dataSize, encrypted)

    /**
     * 嵌入：把 data（文本或文件字节）按 type 藏进 carrier，返回新位图。
     * password 为空/空白 → 不加密。
     */
    fun encode(carrier: Bitmap, type: Int, data: ByteArray, password: String?): Bitmap {
        val w = carrier.width
        val h = carrier.height
        val px = IntArray(w * h)
        carrier.getPixels(px, 0, w, 0, 0, w, h)

        val pwd = password?.takeIf { it.isNotBlank() }
        val sealed = if (pwd != null) SuiteCrypto.seal(data, pwd) else null
        val flags = sealed?.flags ?: 0
        val extra = sealed?.extra ?: EMPTY
        val payload = sealed?.payload ?: data

        val head = ByteArrayOutputStream(8 + extra.size)
        head.write('S'.code); head.write('T'.code)
        head.write(type)
        head.write(flags)
        writeIntBE(head, payload.size)
        head.write(extra)

        val total = 8 + extra.size + payload.size
        val needBits = total.toLong() * 8
        val capBits = px.size.toLong() * 3 * 2
        if (needBits > capBits) {
            throw LsbException("carrier too small: need ${total} B, capacity ${capBits / 8} B")
        }

        // 位流顺序：通道 R(16) → G(8) → B(0) 循环，每通道先低位(bit0)后高位(bit1)
        var pixelIdx = 0
        var chan = 0
        var pos = 0
        fun putByte(byte: Int) {
            var b = 7
            while (b >= 0) {
                val bit = (byte shr b) and 1
                val shift = CHAN_SHIFT[chan]
                val v = px[pixelIdx]
                val cur = (v shr shift) and 0xFF
                val nv = if (pos == 0) (cur and 0xFE) or bit else (cur and 0xFD) or (bit shl 1)
                px[pixelIdx] = (v and CLEAR_MASK[chan]) or (nv shl shift)
                b--
                pos++
                if (pos == 2) {
                    pos = 0
                    chan++
                    if (chan == 3) {
                        chan = 0
                        pixelIdx++
                    }
                }
            }
        }
        for (b in head.toByteArray()) putByte(b.toInt() and 0xFF)
        for (b in payload) putByte(b.toInt() and 0xFF)

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    /** 提取：按头读取载荷；password 与嵌入时一致（加密时），不一致抛"密码错误"。 */
    fun decode(stego: Bitmap, password: String?): Result {
        val w = stego.width
        val h = stego.height
        val px = IntArray(w * h)
        stego.getPixels(px, 0, w, 0, 0, w, h)

        val bits = px.size.toLong() * 3 * 2
        if (bits < 8L * 10) throw LsbException("image too small")

        var pixelIdx = 0
        var chan = 0
        var pos = 0
        var bitsRead = 0L

        fun nextByte(): Int {
            if (bitsRead + 8 > bits) throw LsbException("corrupted header")
            var v = 0
            repeat(8) {
                val shift = CHAN_SHIFT[chan]
                val cur = (px[pixelIdx] shr shift) and 0xFF
                val bit = if (pos == 0) cur and 1 else (cur shr 1) and 1
                v = (v shl 1) or bit
                bitsRead++
                pos++
                if (pos == 2) {
                    pos = 0
                    chan++
                    if (chan == 3) {
                        chan = 0
                        pixelIdx++
                    }
                }
            }
            return v
        }
        fun nextBytes(n: Int): ByteArray = ByteArray(n) { nextByte().toByte() }

        val magic = nextByte()
        val magic2 = nextByte()
        if (magic != 'S'.code || magic2 != 'T'.code) throw LsbException("not an LSB image")
        val type = nextByte()
        val flags = nextByte()
        val len = (nextByte() shl 24) or (nextByte() shl 16) or (nextByte() shl 8) or nextByte()
        if (len < 0) throw LsbException("corrupted payload length")

        val encrypted = (flags and SuiteCrypto.FLAG_ENCRYPTED) != 0
        val extraLen = SuiteCrypto.extraSize(flags)
        val extra = if (extraLen > 0) nextBytes(extraLen) else EMPTY

        if (bitsRead + len.toLong() * 8 > bits) throw LsbException("corrupted payload length")
        val payload = nextBytes(len)
        val data = if (encrypted) {
            val pwd = password?.takeIf { it.isNotBlank() }
                ?: throw LsbException("password required")
            try {
                SuiteCrypto.open(payload, pwd, flags, extra)
            } catch (e: SuiteCrypto.WrongPassword) {
                throw LsbException("wrong password")
            } catch (e: SuiteCrypto.CryptoFailure) {
                throw LsbException(e.message ?: "corrupted header")
            }
        } else {
            payload
        }
        return Result(type, data)
    }

    data class Result(val type: Int, val data: ByteArray)

    private val CHAN_SHIFT = intArrayOf(16, 8, 0)
    private val CLEAR_MASK = intArrayOf(0xFF00FFFF.toInt(), 0xFFFF00FF.toInt(), 0xFFFFFF00.toInt())
    private val EMPTY = ByteArray(0)

    private fun writeIntBE(out: ByteArrayOutputStream, v: Int) {
        out.write((v ushr 24) and 0xFF)
        out.write((v ushr 16) and 0xFF)
        out.write((v ushr 8) and 0xFF)
        out.write(v and 0xFF)
    }
}