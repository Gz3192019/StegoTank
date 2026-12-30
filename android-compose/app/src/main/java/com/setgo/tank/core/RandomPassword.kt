package com.setgo.tank.core

import java.security.SecureRandom

/** 随机强密码生成（v1.0.63）：默认 12 位，去掉 0/O/1/l/I 等易混字符，SecureRandom 取随机源。 */
object RandomPassword {
    private const val CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789"
    private val rng = SecureRandom()

    fun generate(length: Int = 12): String {
        val n = length.coerceIn(6, 64)
        val sb = StringBuilder(n)
        repeat(n) { sb.append(CHARS[rng.nextInt(CHARS.length)]) }
        return sb.toString()
    }
}