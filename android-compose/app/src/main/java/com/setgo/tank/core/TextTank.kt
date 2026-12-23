package com.setgo.tank.core

import java.io.ByteArrayOutputStream

/**
 * 零宽字符文本隐写（v1.0.53）：
 * 把 "ST" 头 + flags + 载荷写成 U+200B(0) / U+200C(1)，用 U+2060 U+200D 开头、U+200D U+2060 结尾包起来，
 * 藏在任意一段普通文字后面。肉眼完全不可见，可配合密码加密与 GZIP 压缩。
 * 注意：部分聊天软件会过滤零宽字符，发送时建议用纯文本 / 代码块或文件方式。
 */
object TextTank {

    const val TYPE_TEXT = 0

    private const val START = "\u2060\u200D"
    private const val END = "\u200D\u2060"
    private const val ZERO = '\u200B'
    private const val ONE = '\u200C'
    private const val MAX_PAYLOAD_BYTES = 256 * 1024

    class TextException(message: String) : Exception(message)

    data class Result(val text: String, val encrypted: Boolean, val compressed: Boolean)

    /** 把 secret 藏进 cover 末尾，返回仍可正常阅读的文本。 */
    fun encode(cover: String, secret: String, password: String?): String {
        val data = secret.toByteArray(Charsets.UTF_8)
        if (data.isEmpty()) throw TextException("empty secret")
        if (data.size > MAX_PAYLOAD_BYTES) throw TextException("payload too large")
        val packed = SuiteCrypto.pack(data, password)
        val head = ByteArrayOutputStream(8 + packed.extra.size)
        head.write('S'.code); head.write('T'.code)
        head.write(TYPE_TEXT)
        head.write(packed.flags)
        val len = packed.payload.size
        head.write((len ushr 24) and 0xFF)
        head.write((len ushr 16) and 0xFF)
        head.write((len ushr 8) and 0xFF)
        head.write(len and 0xFF)
        head.write(packed.extra)
        val all = ByteArrayOutputStream(head.size() + packed.payload.size).apply {
            write(head.toByteArray())
            write(packed.payload)
        }.toByteArray()

        val sb = StringBuilder(cover.length + all.size * 8 + START.length + END.length)
        sb.append(cover)
        sb.append(START)
        for (b in all) {
            var bit = 7
            while (bit >= 0) {
                sb.append(if (((b.toInt() ushr bit) and 1) == 0) ZERO else ONE)
                bit--
            }
        }
        sb.append(END)
        return sb.toString()
    }

    /** 从文本中找出零宽载荷并还原；没有载荷 / 密码错误 / 损坏时抛出 TextException。 */
    fun decode(text: String, password: String?): Result {
        val start = text.indexOf(START)
        val end = if (start >= 0) text.indexOf(END, start + START.length) else -1
        if (start < 0 || end < 0) throw TextException("no hidden text")
        val body = text.substring(start + START.length, end)
        val bytes = ByteArrayOutputStream()
        var cur = 0
        var count = 0
        for (ch in body) {
            val bit = when (ch) {
                ZERO -> 0
                ONE -> 1
                else -> continue
            }
            cur = (cur shl 1) or bit
            count++
            if (count == 8) {
                bytes.write(cur)
                cur = 0
                count = 0
            }
        }
        val all = bytes.toByteArray()
        if (all.size < 8 || all[0] != 'S'.code.toByte() || all[1] != 'T'.code.toByte()) {
            throw TextException("no hidden text")
        }
        val flags = all[3].toInt() and 0xFF
        val len = ((all[4].toInt() and 0xFF) shl 24) or
            ((all[5].toInt() and 0xFF) shl 16) or
            ((all[6].toInt() and 0xFF) shl 8) or
            (all[7].toInt() and 0xFF)
        val extraLen = SuiteCrypto.extraSize(flags)
        if (len < 0 || all.size < 8 + extraLen + len) throw TextException("corrupted payload")
        val extra = all.copyOfRange(8, 8 + extraLen)
        val payload = all.copyOfRange(8 + extraLen, 8 + extraLen + len)
        val pwd = password?.takeIf { it.isNotBlank() }
        if ((flags and SuiteCrypto.FLAG_ENCRYPTED) != 0 && pwd == null) {
            throw TextException("password required")
        }
        val data = try {
            SuiteCrypto.unpack(payload, flags, extra, pwd)
        } catch (e: SuiteCrypto.WrongPassword) {
            throw TextException("wrong password")
        } catch (e: SuiteCrypto.CryptoFailure) {
            throw TextException(e.message ?: "corrupted payload")
        }
        return Result(
            text = String(data, Charsets.UTF_8),
            encrypted = (flags and SuiteCrypto.FLAG_ENCRYPTED) != 0,
            compressed = (flags and SuiteCrypto.FLAG_COMPRESSED) != 0
        )
    }
}