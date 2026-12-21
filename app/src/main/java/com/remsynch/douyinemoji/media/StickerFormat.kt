package com.remsynch.douyinemoji.media

enum class StickerFormat(
    val extension: String,
    val mimeType: String,
) {
    WEBP("webp", "image/webp"),
    GIF("gif", "image/gif"),
    PNG("png", "image/png"),
    JPEG("jpg", "image/jpeg"),
    UNKNOWN("bin", "application/octet-stream"),
    ;

    companion object {
        fun detect(bytes: ByteArray): StickerFormat {
            if (bytes.size >= 12 &&
                bytes[0] == 'R'.code.toByte() &&
                bytes[1] == 'I'.code.toByte() &&
                bytes[2] == 'F'.code.toByte() &&
                bytes[3] == 'F'.code.toByte() &&
                bytes[8] == 'W'.code.toByte() &&
                bytes[9] == 'E'.code.toByte() &&
                bytes[10] == 'B'.code.toByte() &&
                bytes[11] == 'P'.code.toByte()
            ) {
                return WEBP
            }
            if (bytes.size >= 6 && ascii(bytes, 0, 6).let { it == "GIF87a" || it == "GIF89a" }) {
                return GIF
            }
            if (bytes.size >= 8 &&
                bytes[0] == 0x89.toByte() &&
                bytes[1] == 0x50.toByte() &&
                bytes[2] == 0x4E.toByte() &&
                bytes[3] == 0x47.toByte()
            ) {
                return PNG
            }
            if (bytes.size >= 3 &&
                bytes[0] == 0xFF.toByte() &&
                bytes[1] == 0xD8.toByte() &&
                bytes[2] == 0xFF.toByte()
            ) {
                return JPEG
            }
            return UNKNOWN
        }

        private fun ascii(bytes: ByteArray, offset: Int, length: Int): String =
            String(bytes, offset, length, Charsets.ISO_8859_1)
    }
}

/** Container-level inspection that avoids decoding the full image. */
object AnimatedMediaInspector {
    /**
     * GIF is always passed through untouched; for WebP we read the VP8X flags
     * or the presence of an ANIM chunk, so an animated image is never mistaken
     * for a static one.
     */
    fun isAnimated(bytes: ByteArray, format: StickerFormat): Boolean = when (format) {
        StickerFormat.GIF -> true
        StickerFormat.WEBP -> isAnimatedWebp(bytes)
        else -> false
    }

    fun isAnimatedWebp(bytes: ByteArray): Boolean {
        if (bytes.size < 16 || StickerFormat.detect(bytes) != StickerFormat.WEBP) return false
        var offset = 12
        while (offset + 8 <= bytes.size) {
            val fourCc = String(bytes, offset, 4, Charsets.ISO_8859_1)
            val size = readUInt32Le(bytes, offset + 4)
            if (fourCc == "ANIM") return true
            if (fourCc == "VP8X") {
                val flagsOffset = offset + 8
                if (flagsOffset < bytes.size && (bytes[flagsOffset].toInt() and 0x02) != 0) return true
            }
            // RIFF chunks are padded to even sizes.
            val next = offset.toLong() + 8L + size + (size and 1L)
            if (next <= offset.toLong() || next >= bytes.size.toLong()) break
            offset = next.toInt()
        }
        return false
    }

    private fun readUInt32Le(bytes: ByteArray, offset: Int): Long {
        if (offset + 4 > bytes.size) return 0
        return (bytes[offset].toLong() and 0xFF) or
            ((bytes[offset + 1].toLong() and 0xFF) shl 8) or
            ((bytes[offset + 2].toLong() and 0xFF) shl 16) or
            ((bytes[offset + 3].toLong() and 0xFF) shl 24)
    }
}
