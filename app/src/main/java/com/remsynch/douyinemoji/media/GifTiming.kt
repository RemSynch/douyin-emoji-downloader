package com.remsynch.douyinemoji.media

import java.io.DataInputStream
import java.io.File
import java.io.IOException

/** Read GIF block boundaries without decoding pixel data or mistaking LZW bytes for frames. */
data class GifTiming(val frames: Int, val lastDelayCs: Int, val durationCs: Long = 0, val width: Int = 0, val height: Int = 0) {
    companion object {
        fun read(file: File): GifTiming? = try {
            DataInputStream(file.inputStream().buffered()).use { stream ->
                fun byte() = stream.readUnsignedByte()
                fun skip(count: Int) {
                    if (stream.skipBytes(count) != count) throw java.io.EOFException()
                }
                fun palette(flags: Int) {
                    if (flags and 128 != 0) skip(6 shl (flags and 7))
                }
                fun blocks() {
                    while (true) {
                        val length = byte()
                        if (length == 0) return
                        skip(length)
                    }
                }
                if (byte() != 71 || byte() != 73 || byte() != 70) return null
                skip(3)
                val width = byte() + (byte() shl 8)
                val height = byte() + (byte() shl 8)
                var total = 0L
                val flags = byte()
                skip(2)
                palette(flags)
                var count = 0
                var delay = 0
                var last = 0
                loop@ while (true) {
                    when (byte()) {
                        0x3b -> break@loop
                        0x21 -> if (byte() == 0xf9) {
                            if (byte() != 4) return null
                            skip(1)
                            delay = byte() + (byte() shl 8)
                            skip(2)
                        } else blocks()
                        0x2c -> {
                            skip(8)
                            palette(byte())
                            skip(1)
                            blocks()
                            count++
                            last = if (delay < 2) 10 else delay
                            total += last
                            delay = 0
                        }
                        else -> return null
                    }
                }
                if (count > 0) GifTiming(count, last, total, width, height) else null
            }
        } catch (_: IOException) { null }
    }
}
