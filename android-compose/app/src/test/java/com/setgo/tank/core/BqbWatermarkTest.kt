package com.setgo.tank.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BqbWatermarkTest {

    @Test
    fun parsesQueryWatermark() {
        assertEquals("KLMN", BqbWatermark.best("https://example.com/a.png?watermark=klmn"))
    }

    @Test
    fun parsesCdnUrlPath() {
        assertEquals("ABCD", BqbWatermark.best("https://bqb-edge.caozhilou.cn/ABCD.png"))
        assertEquals("QWERT", BqbWatermark.best("https://pro-cs-freq.udeskcs.com/icon/tid26/QWERT.mp4"))
    }

    @Test
    fun parsesChineseShareText() {
        assertEquals("WXYZ", BqbWatermark.best("复制这段文字，水印：wxyz"))
        assertEquals("BCDF", BqbWatermark.best("提取码 BCDF，打开表情包混淆查看"))
    }

    @Test
    fun acceptsBareCodeAndWholeText() {
        assertEquals("QWER", BqbWatermark.best("qwer"))
        assertEquals("GHJK", BqbWatermark.best("GHJK"))
    }

    @Test
    fun ignoresCommonWordsAndInvalidChars() {
        assertNull(BqbWatermark.best("https://www.example.com/https://"))
        assertNull(BqbWatermark.best("IIII"))
        assertNull(BqbWatermark.best("HTTP"))
        assertNull(BqbWatermark.best("2026"))
    }
}