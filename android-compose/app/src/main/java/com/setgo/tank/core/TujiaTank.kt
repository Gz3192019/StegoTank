package com.setgo.tank.core

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.Inflater
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * 图夹（Tujia Pro / tujiapro.com）原生兼容引擎，纯 JVM 实现，不依赖 WebView 与网络。
 *
 * 格式要点（与 tujiapro.com 前端脚本行为对齐）：
 * - payload：u32 BE 文件数 + 每文件 [u32 BE 文件名长度 + UTF-8 文件名 + u64 BE 数据长度 + 数据]
 * - 加密（PRO）：密码 UTF-8 作为 PBKDF2 原始密钥材料，salt="xcn2025"，PBKDF2-HMAC-SHA256 10 万轮 →
 *   AES-256-GCM；输出 = 12 字节随机 IV + ciphertext + 16 字节 tag（与 WebCrypto 输出一致）
 * - PNG：解压 IDAT 得到原始扫描线数据，在尾部追加 payload 后重新 zlib 压缩，替换全部 IDAT，
 *   并在 IEND 前插入 iTXt("Software", 隐藏控制字符标记) 块；提取时按 IHDR 计算原始扫描线大小并截取尾部
 * - GIF：在 0x3B trailer 前插入 Application Extension（21 FF 0B + "STEGDATA V6"）+ 255 字节子块封装的
 *   [u32 BE 长度 + payload] + 0x00 终止块，再补回 0x3B
 * - 其它封面（JPG/WebP 等）：由界面层转成 PNG 后走 PNG 通道（与站点一致）
 */
object TujiaTank {

    data class TujiaFile(val name: String, val data: ByteArray)

    class TujiaException(message: String) : Exception(message)

    /** 嵌入阶段（供界面显示真实进度文案） */
    enum class Stage { PACK, ENCRYPT, WRITE, VERIFY }

    /** 图夹图片结构检测结果 */
    data class ContainerHit(val kind: Kind, val detail: String) {
        enum class Kind { PNG_IDAT, PNG_APPEND, GIF_EXT }
    }

    /** 单次隐藏文件总大小上限，避免手机内存溢出 */
    const val MAX_HIDDEN_BYTES: Long = 96L * 1024 * 1024
    private const val MAX_INFLATE_BYTES: Long = 512L * 1024 * 1024

    private val PNG_SIG = byteArrayOf(
        0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
    )
    private const val GIF_MARK = "STEGDATA V6"
    private const val PBKDF2_SALT = "xcn2025"
    private const val PBKDF2_ITERATIONS = 100_000
    // PNG 隐藏标记块文本：\b \t \n \v \f \r
    private val PNG_MARKER_TEXT = byteArrayOf(0x08, 0x09, 0x0A, 0x0B, 0x0C, 0x0D)

    fun isPng(bytes: ByteArray): Boolean =
        bytes.size >= 8 && (0 until 8).all { bytes[it] == PNG_SIG[it] }

    fun isGif(bytes: ByteArray): Boolean =
        bytes.size >= 6 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() &&
            bytes[2] == 'F'.code.toByte() && bytes[3] == '8'.code.toByte() &&
            (bytes[4] == '7'.code.toByte() || bytes[4] == '9'.code.toByte()) &&
            bytes[5] == 'a'.code.toByte()

    // ---------------- payload ----------------

    /** 打包多个文件为图夹二进制 payload（大端）。 */
    fun buildPayload(files: List<TujiaFile>): ByteArray {
        var total = 4L
        val names = ArrayList<ByteArray>(files.size)
        for (f in files) {
            val nb = f.name.toByteArray(Charsets.UTF_8)
            names.add(nb)
            total += 4L + nb.size + 8L + f.data.size
            if (total > Int.MAX_VALUE) throw TujiaException("隐藏文件过大，超出单张图片承载范围")
        }
        val buf = ByteBuffer.allocate(total.toInt()).order(ByteOrder.BIG_ENDIAN)
        buf.putInt(files.size)
        for (i in files.indices) {
            val f = files[i]
            val nb = names[i]
            buf.putInt(nb.size)
            buf.put(nb)
            buf.putLong(f.data.size.toLong())
            buf.put(f.data)
        }
        return buf.array()
    }

    /** 解析 payload，带完整边界校验，损坏/非图夹数据抛 [TujiaException]。 */
    fun parsePayload(bytes: ByteArray): List<TujiaFile> {
        if (bytes.size < 4) throw TujiaException("隐藏数据过短，可能不是图夹图片")
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN)
        val count = buf.getInt()
        if (count < 0 || count > 100_000) throw TujiaException("隐藏数据损坏（文件数量异常）")
        val out = ArrayList<TujiaFile>(count.coerceAtMost(256))
        for (i in 0 until count) {
            if (buf.remaining() < 4) throw TujiaException("隐藏数据截断（文件名长度）")
            val nameLen = buf.getInt()
            if (nameLen < 0 || nameLen > buf.remaining() || nameLen > 1_000_000) {
                throw TujiaException("隐藏数据损坏（文件名截断或密码错误）")
            }
            val nameBytes = ByteArray(nameLen)
            buf.get(nameBytes)
            val name = String(nameBytes, Charsets.UTF_8)
            if (buf.remaining() < 8) throw TujiaException("隐藏数据截断（文件大小）")
            val dataLen = buf.getLong()
            if (dataLen < 0 || dataLen > buf.remaining().toLong()) {
                throw TujiaException("隐藏数据损坏（文件数据截断或密码错误）")
            }
            val data = ByteArray(dataLen.toInt())
            buf.get(data)
            out.add(TujiaFile(name, data))
        }
        return out
    }

    // ---------------- 加密（图夹 PRO 兼容） ----------------

    fun encryptPayload(payload: ByteArray, password: String): ByteArray {
        val key = pbkdf2Sha256(password.toByteArray(Charsets.UTF_8), PBKDF2_SALT.toByteArray(Charsets.UTF_8), PBKDF2_ITERATIONS, 32)
        val iv = ByteArray(12)
        SecureRandom().nextBytes(iv)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        val ct = cipher.doFinal(payload)
        return iv + ct
    }

    fun decryptPayload(blob: ByteArray, password: String): ByteArray {
        if (blob.size < 12 + 16) throw TujiaException("密码错误或图片损坏")
        val iv = blob.copyOfRange(0, 12)
        val ct = blob.copyOfRange(12, blob.size)
        return try {
            val key = pbkdf2Sha256(password.toByteArray(Charsets.UTF_8), PBKDF2_SALT.toByteArray(Charsets.UTF_8), PBKDF2_ITERATIONS, 32)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
            cipher.doFinal(ct)
        } catch (e: Exception) {
            throw TujiaException("密码错误或图片损坏")
        }
    }

    /** PBKDF2-HMAC-SHA256，按 UTF-8 原始字节实现，保证与 WebCrypto（含中文密码）逐字节一致。 */
    private fun pbkdf2Sha256(password: ByteArray, salt: ByteArray, iterations: Int, dkLen: Int): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(password, "HmacSHA256"))
        val hLen = 32
        val blocks = (dkLen + hLen - 1) / hLen
        val out = ByteArray(blocks * hLen)
        val intBuf = ByteArray(4)
        for (b in 1..blocks) {
            intBuf[0] = (b ushr 24).toByte(); intBuf[1] = (b ushr 16).toByte()
            intBuf[2] = (b ushr 8).toByte(); intBuf[3] = b.toByte()
            mac.update(salt)
            mac.update(intBuf)
            var u = mac.doFinal()
            val t = u.copyOf()
            for (i in 2..iterations) {
                u = mac.doFinal(u)
                for (k in 0 until hLen) t[k] = (t[k].toInt() xor u[k].toInt()).toByte()
            }
            System.arraycopy(t, 0, out, (b - 1) * hLen, hLen)
        }
        return if (out.size == dkLen) out else out.copyOf(dkLen)
    }

    // ---------------- 对外嵌入 / 提取 ----------------

    /**
     * 将文件列表嵌入封面图。
     * @param coverBytes PNG 或 GIF 字节（其它格式请先由调用方转 PNG）
     * @param password 非空（去空白后非空）时启用 PRO AES-256-GCM 加密
     * @return 生成的图夹图片字节（PNG 或 GIF），MIME 与输入封面类型一致
     */
    fun embed(
        coverBytes: ByteArray,
        files: List<TujiaFile>,
        password: String?,
        onStage: (Stage) -> Unit = {}
    ): ByteArray {
        if (files.isEmpty()) throw TujiaException("请先选择要隐藏的文件")
        val total = files.sumOf { it.data.size.toLong() } + files.sumOf { it.name.toByteArray(Charsets.UTF_8).size.toLong() + 16 }
        if (total > MAX_HIDDEN_BYTES) {
            throw TujiaException("隐藏文件共 ${total / 1024 / 1024} MB，超过单次 ${MAX_HIDDEN_BYTES / 1024 / 1024} MB 上限")
        }
        onStage(Stage.PACK)
        var payload = buildPayload(files)
        if (!password.isNullOrBlank()) {
            onStage(Stage.ENCRYPT)
            payload = encryptPayload(payload, password)
        }
        onStage(Stage.WRITE)
        val out = when {
            isPng(coverBytes) -> embedPng(coverBytes, payload)
            isGif(coverBytes) -> embedGif(coverBytes, payload)
            else -> throw TujiaException("封面仅支持 PNG / GIF（其它格式需先转为 PNG）")
        }
        // 落盘前自检：原始载体数据必须能完整读回，与待写入 payload 逐字节一致
        onStage(Stage.VERIFY)
        val readBack = when {
            isPng(out) -> extractPng(out)
            else -> extractGif(out)
        }
        if (!readBack.contentEquals(payload)) throw TujiaException("生成自检失败，请更换封面或重试")
        return out
    }

    /**
     * 从图夹图片中提取文件。
     * @param password 加密图片需传入正确密码；无密码图片传 null/空串
     */
    fun extract(imageBytes: ByteArray, password: String?): List<TujiaFile> {
        val payload = when {
            isPng(imageBytes) -> extractPng(imageBytes)
            isGif(imageBytes) -> extractGif(imageBytes)
            else -> throw TujiaException("仅支持 PNG / GIF 图夹图片（直接发图压缩或转码后无法恢复）")
        }
        if (payload.isEmpty()) throw TujiaException("未找到隐藏数据，可能不是图夹图片或已被压缩")
        val plain = if (!password.isNullOrBlank()) decryptPayload(payload, password) else payload
        return parsePayload(plain)
    }

    // ---------------- PNG ----------------

    private class PngChunk(val type: String, val data: ByteArray)

    private fun parsePngChunks(bytes: ByteArray): List<PngChunk> {
        if (!isPng(bytes)) throw TujiaException("不是有效的 PNG 文件")
        val list = ArrayList<PngChunk>(16)
        var p = 8
        while (p + 12 <= bytes.size) {
            val len = readBe32(bytes, p)
            if (len < 0 || p + 12L + len > bytes.size) throw TujiaException("PNG 分块长度损坏")
            val type = String(bytes, p + 4, 4, Charsets.US_ASCII)
            val data = bytes.copyOfRange(p + 8, p + 8 + len)
            list.add(PngChunk(type, data))
            p += 12 + len
            if (type == "IEND") break
        }
        if (list.isEmpty()) throw TujiaException("PNG 缺少有效分块")
        return list
    }

    private fun writeChunk(out: ByteArrayOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        val lenBytes = ByteArray(4)
        writeBe32(lenBytes, 0, data.size)
        out.write(lenBytes)
        out.write(typeBytes)
        out.write(data)
        val crc = CRC32()
        crc.update(typeBytes)
        crc.update(data)
        val crcBytes = ByteArray(4)
        writeBe32(crcBytes, 0, crc.value.toInt())
        out.write(crcBytes)
    }

    private fun embedPng(cover: ByteArray, payload: ByteArray): ByteArray {
        val chunks = parsePngChunks(cover)
        var idatSize = 0
        for (c in chunks) if (c.type == "IDAT") idatSize += c.data.size
        if (idatSize == 0) throw TujiaException("PNG 缺少 IDAT 图像数据")
        val idat = ByteArray(idatSize)
        var off = 0
        for (c in chunks) if (c.type == "IDAT") { System.arraycopy(c.data, 0, idat, off, c.data.size); off += c.data.size }
        val raw = inflateAll(idat)
        val combined = ByteArray(raw.size + payload.size)
        System.arraycopy(raw, 0, combined, 0, raw.size)
        System.arraycopy(payload, 0, combined, raw.size, payload.size)
        val compressed = deflateAll(combined)

        // iTXt Software 标记块（keyword\0 + flag\0 + method\0 + lang\0 + translated\0 + 控制字符）
        val marker = ByteArrayOutputStream()
        marker.write("Software".toByteArray(Charsets.US_ASCII))
        marker.write(0); marker.write(0); marker.write(0); marker.write(0); marker.write(0)
        marker.write(PNG_MARKER_TEXT)

        val out = ByteArrayOutputStream(cover.size + payload.size + 128)
        out.write(PNG_SIG)
        var idatWritten = false
        var iendWritten = false
        for (c in chunks) {
            when (c.type) {
                "IDAT" -> {
                    if (!idatWritten) {
                        writeChunk(out, "IDAT", compressed)
                        idatWritten = true
                    }
                }
                "IEND" -> {
                    writeChunk(out, "iTXt", marker.toByteArray())
                    writeChunk(out, "IEND", c.data)
                    iendWritten = true
                }
                else -> writeChunk(out, c.type, c.data)
            }
        }
        if (!idatWritten) throw TujiaException("PNG 重写 IDAT 失败")
        if (!iendWritten) writeChunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    private fun extractPng(bytes: ByteArray): ByteArray {
        // 1) IEND 之后追加的旧格式（4 字节长度前缀 / 裸数据）
        val chunks = parsePngChunks(bytes)
        var p = 8
        var iendEnd = -1
        for (c in chunks) {
            val len = readBe32(bytes, p)
            p += 12 + len
            if (c.type == "IEND") { iendEnd = p; break }
        }
        if (iendEnd in 0 until bytes.size) {
            val trailer = bytes.copyOfRange(iendEnd, bytes.size)
            if (trailer.isNotEmpty()) {
                val s = String(trailer, 0, minOf(trailer.size, 40), Charsets.UTF_8)
                // 跳过旧 DYNAMIC 动态混淆格式（当前站点已改为 IDAT 通道），避免误当有效 payload
                if (!s.startsWith("DYNAMIC_V2_") && !s.startsWith("DYNAMIC_") && !s.startsWith("|||ENCRYPT_DELIMITER|||")) {
                    if (trailer.size >= 4) {
                        val n = readBe32(trailer, 0)
                        if (n > 0 && n == trailer.size - 4) return trailer.copyOfRange(4, trailer.size)
                    }
                    return trailer
                }
            }
        }
        // 2) 标准图夹：IDAT 解压后的像素扫描线之后追加的数据
        var idatSize = 0
        for (c in chunks) if (c.type == "IDAT") idatSize += c.data.size
        if (idatSize == 0) throw TujiaException("PNG 缺少 IDAT 数据")
        val idat = ByteArray(idatSize)
        var off = 0
        for (c in chunks) if (c.type == "IDAT") { System.arraycopy(c.data, 0, idat, off, c.data.size); off += c.data.size }
        val raw = inflateAll(idat)
        val ihdr = chunks.firstOrNull { it.type == "IHDR" }?.data ?: throw TujiaException("PNG 缺少 IHDR")
        if (ihdr.size < 13) throw TujiaException("PNG IHDR 损坏")
        val w = readBe32(ihdr, 0).toLong() and 0xFFFFFFFFL
        val h = readBe32(ihdr, 4).toLong() and 0xFFFFFFFFL
        val bitDepth = ihdr[8].toInt() and 0xFF
        val colorType = ihdr[9].toInt() and 0xFF
        val interlace = ihdr[12].toInt() and 0xFF
        val expected: Long = expectedRawSize(w, h, bitDepth, colorType, interlace)
        if (expected <= 0 || raw.size <= expected) throw TujiaException("未找到隐藏数据，可能不是图夹图片或已被压缩")
        if (expected > Int.MAX_VALUE) throw TujiaException("PNG 尺寸过大，无法解析")
        return raw.copyOfRange(expected.toInt(), raw.size)
    }

    /**
     * 计算 PNG 解压后的扫描线总字节数（含过滤字节），支持非隔行与 Adam7 隔行。
     * 行字节数按 PNG 规范向上取整到整字节，兼容 1/2/4/8/16 位深。
     */
    private fun expectedRawSize(w: Long, h: Long, bitDepth: Int, colorType: Int, interlace: Int): Long {
        val samples = when (colorType) {
            0 -> 1
            2 -> 3
            3 -> 1
            4 -> 2
            6 -> 4
            else -> 4
        }
        val bitsPerPixel = if (colorType == 3) bitDepth.toLong() else samples.toLong() * bitDepth
        if (bitsPerPixel <= 0 || w <= 0 || h <= 0) return -1
        fun rowBytes(pw: Long): Long = (pw * bitsPerPixel + 7) / 8
        if (interlace == 0) return h * (1 + rowBytes(w))
        if (interlace != 1) return -1
        val sx = intArrayOf(0, 4, 0, 2, 0, 1, 0)
        val sy = intArrayOf(0, 0, 4, 0, 2, 0, 1)
        val dx = intArrayOf(8, 8, 4, 4, 2, 2, 1)
        val dy = intArrayOf(8, 8, 8, 4, 4, 2, 2)
        var total = 0L
        for (i in 0 until 7) {
            val pw = if (w <= sx[i]) 0L else (w - sx[i] + dx[i] - 1) / dx[i]
            val ph = if (h <= sy[i]) 0L else (h - sy[i] + dy[i] - 1) / dy[i]
            if (pw > 0 && ph > 0) total += ph * (1 + rowBytes(pw))
        }
        return total
    }

    /**
     * 结构级检测：判断文件是否带有图夹隐藏数据特征（不解析文件内容）。
     * 供隐写检测页使用，返回 null 表示未发现图夹结构特征。
     */
    fun inspectContainer(bytes: ByteArray): ContainerHit? {
        return try {
            when {
                isGif(bytes) -> {
                    val marker = byteArrayOf(0x21, 0xFF.toByte(), 0x0B) + GIF_MARK.toByteArray(Charsets.US_ASCII)
                    if (indexOf(bytes, marker) >= 0) ContainerHit(ContainerHit.Kind.GIF_EXT, "GIF Application Extension · $GIF_MARK")
                    else null
                }
                isPng(bytes) -> {
                    val chunks = parsePngChunks(bytes)
                    var hasMarker = false
                    for (c in chunks) {
                        if (c.type == "iTXt" && c.data.size >= 8 &&
                            String(c.data, 0, 8, Charsets.US_ASCII) == "Software" &&
                            c.data.containsSubsequence(PNG_MARKER_TEXT)
                        ) { hasMarker = true; break }
                    }
                    var rawPayloadLen = -1
                    try { rawPayloadLen = extractPng(bytes).size } catch (_: Throwable) { }
                    when {
                        rawPayloadLen > 0 -> ContainerHit(
                            ContainerHit.Kind.PNG_IDAT,
                            "PNG IDAT 尾部附加 ${rawPayloadLen} B" + if (hasMarker) " · iTXt 标记" else ""
                        )
                        hasMarker -> ContainerHit(ContainerHit.Kind.PNG_IDAT, "PNG iTXt Software 标记")
                        else -> null
                    }
                }
                else -> null
            }
        } catch (_: Throwable) { null }
    }

    private fun ByteArray.containsSubsequence(needle: ByteArray): Boolean {
        if (needle.isEmpty()) return true
        if (size < needle.size) return false
        outer@ for (i in 0..size - needle.size) {
            for (j in needle.indices) if (this[i + j] != needle[j]) continue@outer
            return true
        }
        return false
    }

    private fun inflateAll(data: ByteArray): ByteArray {
        val inf = Inflater()
        inf.setInput(data)
        val out = ByteArrayOutputStream(data.size.coerceAtLeast(64) * 2)
        val buf = ByteArray(16 * 1024)
        try {
            while (!inf.finished()) {
                val n = inf.inflate(buf)
                if (n > 0) {
                    if (out.size().toLong() + n > MAX_INFLATE_BYTES) throw TujiaException("PNG 解压数据过大，已中止")
                    out.write(buf, 0, n)
                } else if (inf.needsInput() || inf.needsDictionary()) break
            }
        } catch (e: Exception) {
            throw TujiaException("PNG 图像数据解压失败")
        } finally {
            inf.end()
        }
        return out.toByteArray()
    }

    private fun deflateAll(data: ByteArray): ByteArray {
        val def = Deflater(Deflater.DEFAULT_COMPRESSION, false)
        def.setInput(data)
        def.finish()
        val out = ByteArrayOutputStream(data.size.coerceAtMost(1 shl 20) + 64)
        val buf = ByteArray(16 * 1024)
        try {
            while (!def.finished()) {
                val n = def.deflate(buf)
                if (n > 0) out.write(buf, 0, n)
            }
        } finally {
            def.end()
        }
        return out.toByteArray()
    }

    // ---------------- GIF ----------------

    private fun embedGif(cover: ByteArray, payload: ByteArray): ByteArray {
        if (cover.isEmpty() || cover[cover.size - 1] != 0x3B.toByte()) {
            throw TujiaException("GIF 文件尾标记缺失，无法嵌入")
        }
        val lenPrefixed = ByteArray(4 + payload.size)
        writeBe32(lenPrefixed, 0, payload.size)
        System.arraycopy(payload, 0, lenPrefixed, 4, payload.size)

        val out = ByteArrayOutputStream(cover.size + payload.size + 64)
        out.write(cover, 0, cover.size - 1)
        // Application Extension: 21 FF 0B + 11 字节标识 "STEGDATA V6"
        out.write(0x21); out.write(0xFF); out.write(0x0B)
        out.write(GIF_MARK.toByteArray(Charsets.US_ASCII))
        var offset = 0
        while (offset < lenPrefixed.size) {
            val n = minOf(255, lenPrefixed.size - offset)
            out.write(n)
            out.write(lenPrefixed, offset, n)
            offset += n
        }
        out.write(0) // 子块终止
        out.write(0x3B) // GIF trailer
        return out.toByteArray()
    }

    private fun extractGif(bytes: ByteArray): ByteArray {
        val marker = byteArrayOf(0x21, 0xFF.toByte(), 0x0B) + GIF_MARK.toByteArray(Charsets.US_ASCII)
        val pos = indexOf(bytes, marker)
        if (pos < 0) throw TujiaException("未找到隐藏数据，可能不是图夹 GIF 或已被压缩")
        var p = pos + marker.size
        val out = ByteArrayOutputStream()
        while (p < bytes.size) {
            val len = bytes[p].toInt() and 0xFF
            p++
            if (len == 0) break
            if (p + len > bytes.size) throw TujiaException("GIF 隐藏数据截断")
            out.write(bytes, p, len)
            p += len
        }
        val data = out.toByteArray()
        if (data.size < 4) throw TujiaException("GIF 隐藏数据损坏")
        val n = readBe32(data, 0)
        if (n > 0 && n == data.size - 4) return data.copyOfRange(4, data.size)
        return data
    }

    // ---------------- 字节工具 ----------------

    private fun indexOf(hay: ByteArray, needle: ByteArray): Int {
        if (needle.isEmpty() || hay.size < needle.size) return -1
        outer@ for (i in 0..hay.size - needle.size) {
            for (j in needle.indices) {
                if (hay[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun readBe32(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 24) or ((b[off + 1].toInt() and 0xFF) shl 16) or
            ((b[off + 2].toInt() and 0xFF) shl 8) or (b[off + 3].toInt() and 0xFF)

    private fun writeBe32(b: ByteArray, off: Int, v: Int) {
        b[off] = (v ushr 24).toByte(); b[off + 1] = (v ushr 16).toByte()
        b[off + 2] = (v ushr 8).toByte(); b[off + 3] = v.toByte()
    }
}