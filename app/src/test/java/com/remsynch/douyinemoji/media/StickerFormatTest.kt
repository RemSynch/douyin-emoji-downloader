package com.remsynch.douyinemoji.media

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickerFormatTest {
    @Test
    fun `detects the supported container formats`() {
        assertEquals(StickerFormat.PNG, StickerFormat.detect(byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 13, 10, 26, 10)))
        assertEquals(StickerFormat.JPEG, StickerFormat.detect(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())))
        assertEquals(StickerFormat.GIF, StickerFormat.detect("GIF89a0000".encodeToByteArray()))
        assertEquals(StickerFormat.WEBP, StickerFormat.detect(webpHeader(flags = 0, payloadSize = 4)))
        assertEquals(StickerFormat.UNKNOWN, StickerFormat.detect("not an image".encodeToByteArray()))
    }

    @Test
    fun `reads the VP8X animation flag`() {
        assertTrue(AnimatedMediaInspector.isAnimatedWebp(webpHeader(flags = 0x02, payloadSize = 10)))
        assertFalse(AnimatedMediaInspector.isAnimatedWebp(webpHeader(flags = 0x00, payloadSize = 10)))
    }

    @Test
    fun `detects an ANIM chunk`() {
        val bytes = "RIFF".encodeToByteArray() +
            byteArrayOf(0, 0, 0, 0) +
            "WEBP".encodeToByteArray() +
            "ANIM".encodeToByteArray() +
            byteArrayOf(6, 0, 0, 0) +
            byteArrayOf(0, 0, 0, 0, 0, 0)
        assertTrue(AnimatedMediaInspector.isAnimatedWebp(bytes))
    }

    @Test
    fun `gif is treated as animated pass-through`() {
        val gif = "GIF89a0000".encodeToByteArray()
        assertTrue(AnimatedMediaInspector.isAnimated(gif, StickerFormat.GIF))
        assertFalse(AnimatedMediaInspector.isAnimated(gif, StickerFormat.PNG))
    }

    private fun webpHeader(flags: Int, payloadSize: Int): ByteArray {
        val header = "RIFF".encodeToByteArray() +
            byteArrayOf(0, 0, 0, 0) +
            "WEBP".encodeToByteArray() +
            "VP8X".encodeToByteArray() +
            byteArrayOf(payloadSize.toByte(), 0, 0, 0)
        val payload = ByteArray(payloadSize)
        if (payloadSize > 0) payload[0] = flags.toByte()
        return header + payload
    }
}
