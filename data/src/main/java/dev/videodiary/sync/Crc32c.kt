package dev.videodiary.sync

import java.io.File
import java.util.Base64

/** CRC-32C (Castagnoli), the checksum that Cloud Storage reports. java.util.zip.CRC32C needs Android 14. */
class Crc32c {
    private var crc = -1

    val value: Int get() = crc.inv()

    fun update(bytes: ByteArray, length: Int = bytes.size) {
        for (i in 0 until length) crc = TABLE[(crc xor bytes[i].toInt()) and 0xFF] xor (crc ushr 8)
    }

    companion object {
        private val TABLE = IntArray(256) { index ->
            var value = index
            repeat(8) { value = if (value and 1 != 0) (value ushr 1) xor 0x82F63B78.toInt() else value ushr 1 }
            value
        }

        /** Base64 of the big-endian value, the form used by the Cloud Storage API. */
        fun ofFile(file: File): String {
            val crc = Crc32c()
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    crc.update(buffer, read)
                }
            }
            val bytes = ByteArray(4) { (crc.value ushr (24 - 8 * it)).toByte() }
            return Base64.getEncoder().encodeToString(bytes)
        }
    }
}
