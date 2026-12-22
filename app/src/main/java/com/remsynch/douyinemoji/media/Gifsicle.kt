package com.remsynch.douyinemoji.media

import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Run the packaged CLI in its own process. No shell or network, one output per export. */
internal class Gifsicle(nativeDir: String) {
    private val binary = File(nativeDir, "libgifsicle.so")

    fun compress(input: File, output: File): Boolean {
        output.delete()
        return try {
            val process = ProcessBuilder(
                binary.absolutePath, "-O2", "--lossy=70", "--careful",
                input.absolutePath, "-o", output.absolutePath,
            ).redirectErrorStream(true).redirectOutput(File("/dev/null")).start()
            try {
                process.waitFor(45, TimeUnit.SECONDS) && process.exitValue() == 0 && output.length() > 0
            } finally {
                if (process.isAlive) process.destroyForcibly()
            }
        } catch (_: IOException) {
            false
        }
    }
}
