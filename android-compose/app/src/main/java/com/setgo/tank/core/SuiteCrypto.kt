package com.setgo.tank.core

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * 套件统一加密层（v1.0.31 起 AEAD v2，v1.0.53 起支持透明压缩）：
 *
 * - 新写入（flags bit1 = 1，AEAD v2）：密码 → PBKDF2-HMAC-SHA256（120000 轮 + 16B 随机盐）→ AES-256-GCM，
 *   12B 随机 nonce，16B 认证标签。防彩虹表 / 离线暴力破解，密文被篡改或密码错误会认证失败。
 * - 透明压缩（flags bit2 = 1）：GZIP 后体积确实变小时才写入，解包时按标记自动解压。
 *   文本、日志、JSON 等可压缩载体能显著提高 LSB / JPEG 可用容量。
 * - 旧图兼容（flags bit0 = 1 且 bit1 = 0，CBC v1）：沿用原 SHA-256 截断 16B 密钥 + AES-128-CBC/PKCS5 + 16B IV，
 *   仅用于解密 v1.0.29 及更早版本生成的图片，新数据不再写入该格式。
 *
 * 头部仍为 8 字节公共头："ST" | type | flags | len(4, 大端，载荷长度)；其后紧跟本格式的 extra：
 * - v1：IV(16)
 * - v2：salt(16) + nonce(12)
 */
object SuiteCrypto {

    const val FLAG_ENCRYPTED = 1
    const val FLAG_AEAD = 2
    const val FLAG_COMPRESSED = 4

    const val HEADER_BYTES = 8
    const val SALT_BYTES = 16
    const val NONCE_BYTES = 12
    const val TAG_BYTES = 16
    const val IV_BYTES = 16
    const val EXTRA_V2 = SALT_BYTES + NONCE_BYTES
    private const val PBKDF2_ITERATIONS = 120_000
    private const val GCM_TAG_BITS = 128
    /** 解压上限，避免畸形载荷造成内存耗尽（实际载体容量远低于此值）。 */
    private const val MAX_PLAIN_BYTES = 128 * 1024 * 1024

    private val RANDOM = SecureRandom()

    class WrongPassword : Exception("wrong password")
    class CryptoFailure(message: String) : Exception(message)

    data class Sealed(val flags: Int, val extra: ByteArray, val payload: ByteArray)

    /** 打包结果：统一承载 flags / extra / payload，供 LSB / JPEG 等载体直接写入。 */
    data class Packed(val flags: Int, val extra: ByteArray, val payload: ByteArray)

    /** 按 flags 返回随头存储的额外字段长度（0 / IV 16 / salt+nonce 28）。 */
    fun extraSize(flags: Int): Int = when {
        (flags and FLAG_ENCRYPTED) == 0 -> 0
        (flags and FLAG_AEAD) != 0 -> EXTRA_V2
        else -> IV_BYTES
    }

    /** 新写入加密载荷的总大小（含公共头 + extra + 密文与认证标签），用于容量提示。 */
    fun totalSize(plainBytes: Int, encrypted: Boolean): Int =
        HEADER_BYTES + plainBytes + if (encrypted) EXTRA_V2 + TAG_BYTES else 0

    /** 按实际内容估算打包后大小（含透明压缩判断），不做密钥派生，可用于容量条实时预估。 */
    fun estimatePackedSize(data: ByteArray, encrypted: Boolean, compress: Boolean = true): Int {
        val body = if (compress) {
            runCatching { gzip(data).size }.getOrNull()?.coerceAtMost(data.size) ?: data.size
        } else data.size
        return totalSize(body, encrypted)
    }

    /** 新格式加密：PBKDF2 + AES-256-GCM，flags = ENCRYPTED | AEAD。 */
    fun seal(data: ByteArray, password: String): Sealed {
        val salt = ByteArray(SALT_BYTES).also { RANDOM.nextBytes(it) }
        val nonce = ByteArray(NONCE_BYTES).also { RANDOM.nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
        val payload = cipher.doFinal(data)
        val extra = ByteArray(EXTRA_V2)
        System.arraycopy(salt, 0, extra, 0, SALT_BYTES)
        System.arraycopy(nonce, 0, extra, SALT_BYTES, NONCE_BYTES)
        return Sealed(FLAG_ENCRYPTED or FLAG_AEAD, extra, payload)
    }

    /**
     * 统一打包：按需透明压缩（仅在更小时启用）+ 可选加密。
     * 与旧版写入完全兼容：不压缩、不加密时 flags=0，载荷就是原字节。
     */
    fun pack(data: ByteArray, password: String?, compress: Boolean = true): Packed {
        var body = data
        var compressed = false
        if (compress) {
            val z = runCatching { gzip(data) }.getOrNull()
            if (z != null && z.size < data.size) {
                body = z
                compressed = true
            }
        }
        val pwd = password?.takeIf { it.isNotBlank() }
        val sealed = if (pwd != null) seal(body, pwd) else null
        var flags = sealed?.flags ?: 0
        if (compressed) flags = flags or FLAG_COMPRESSED
        return Packed(
            flags = flags,
            extra = sealed?.extra ?: EMPTY,
            payload = sealed?.payload ?: body
        )
    }

    /** 统一解包：先按 flags 解密，再按 FLAG_COMPRESSED 解压。 */
    fun unpack(payload: ByteArray, flags: Int, extra: ByteArray, password: String?): ByteArray {
        val decrypted = if ((flags and FLAG_ENCRYPTED) != 0) {
            val pwd = password?.takeIf { it.isNotBlank() } ?: throw WrongPassword()
            open(payload, pwd, flags, extra)
        } else {
            payload
        }
        if ((flags and FLAG_COMPRESSED) == 0) return decrypted
        return try {
            gunzip(decrypted)
        } catch (e: IOException) {
            throw CryptoFailure("compressed payload corrupted")
        }
    }

    /** 解密：根据 flags 自动选择 AES-GCM(v2) 或 AES-CBC(v1)；任何失败统一抛 WrongPassword。 */
    fun open(payload: ByteArray, password: String, flags: Int, extra: ByteArray): ByteArray {
        return try {
            if ((flags and FLAG_AEAD) != 0) {
                if (extra.size < EXTRA_V2) throw CryptoFailure("corrupted header")
                val salt = extra.copyOfRange(0, SALT_BYTES)
                val nonce = extra.copyOfRange(SALT_BYTES, EXTRA_V2)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(deriveKey(password, salt), "AES"), GCMParameterSpec(GCM_TAG_BITS, nonce))
                cipher.doFinal(payload)
            } else {
                if (extra.size < IV_BYTES) throw CryptoFailure("corrupted header")
                val key = MessageDigest.getInstance("SHA-256")
                    .digest(password.toByteArray(Charsets.UTF_8)).copyOf(16)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(extra.copyOfRange(0, IV_BYTES)))
                cipher.doFinal(payload)
            }
        } catch (e: WrongPassword) {
            throw e
        } catch (e: CryptoFailure) {
            throw e
        } catch (e: Exception) {
            throw WrongPassword()
        }
    }

    private fun gzip(data: ByteArray): ByteArray {
        val bos = ByteArrayOutputStream()
        GZIPOutputStream(bos).use { it.write(data) }
        return bos.toByteArray()
    }

    private fun gunzip(data: ByteArray): ByteArray {
        GZIPInputStream(ByteArrayInputStream(data)).use { input ->
            val bos = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            while (true) {
                val n = input.read(buf)
                if (n < 0) break
                if (bos.size() + n > MAX_PLAIN_BYTES) throw IOException("payload too large")
                bos.write(buf, 0, n)
            }
            return bos.toByteArray()
        }
    }

    private fun deriveKey(password: String, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
    }

    private val EMPTY = ByteArray(0)
}