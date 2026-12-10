package com.cortex.engine.core.storage

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Binary container formats recovered from the reference engine's data directory.
 *
 * Two formats exist, both little-endian:
 *
 *  1. **int32 records** — `system/uid.conf`, `system/user.conf`,
 *     `system/shared-user.conf`. Reference bytes observed on device:
 *
 *         uid.conf          01 00 00 00 00 00 00 00
 *         user.conf         01 00 00 00 01 00 00 00 00 00 00 00 00 00 00 00
 *                           ff ff ff ff 00 00 00 00 00 00 00 00
 *         shared-user.conf  00 00 00 00
 *
 *     i.e. a leading count followed by fixed-width int32 values.
 *
 *  2. **length-prefixed UTF-16LE strings** — `data/app/<pkg>/package.conf`.
 *     Reference header: `1f 00 00 00` followed by UTF-16LE characters, so the
 *     prefix is a character count, not a byte count.
 *
 * Both writers below are byte-exact for the observed cases; the files are
 * rewritten atomically through a temp file + rename so a kill cannot truncate
 * them the way a bare `writeText` would.
 */
object PrototypeConf {

    // ---------------------------------------------------------------- int32

    fun writeInts(target: File, values: List<Int>) {
        val buffer = ByteBuffer.allocate(values.size * 4).order(ByteOrder.LITTLE_ENDIAN)
        values.forEach(buffer::putInt)
        writeAtomic(target, buffer.array())
    }

    fun readInts(source: File): List<Int> {
        if (!source.exists() || source.length() < 4) return emptyList()
        val bytes = source.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = ArrayList<Int>(bytes.size / 4)
        while (buffer.remaining() >= 4) out.add(buffer.int)
        return out
    }

    // ------------------------------------------------------- utf16 strings

    fun writeStrings(target: File, strings: List<String>) {
        val out = ByteArrayOutputStream(strings.sumOf { 4 + it.length * 2 } + 64)
        strings.forEach { value ->
            val length = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(value.length).array()
            out.write(length)
            value.forEach { ch ->
                out.write(ch.code and 0xFF)
                out.write((ch.code shr 8) and 0xFF)
            }
        }
        writeAtomic(target, out.toByteArray())
    }

    fun readStrings(source: File): List<String> {
        if (!source.exists()) return emptyList()
        val bytes = source.readBytes()
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val out = ArrayList<String>()
        while (buffer.remaining() >= 4) {
            val count = buffer.int
            if (count < 0 || count > (1 shl 20)) break
            if (buffer.remaining() < count * 2) break
            val chars = CharArray(count) { buffer.short.toInt().toChar() }
            out.add(String(chars))
        }
        return out
    }

    // ------------------------------------------------------------- helpers

    /**
     * Writes through `<name>.tmp` then renames. `File.renameTo` is atomic on the
     * same filesystem, which is the only guarantee this layout needs.
     */
    private fun writeAtomic(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: error("no parent for ${target.absolutePath}")
        if (!parent.exists() && !parent.mkdirs() && !parent.isDirectory) {
            error("cannot create ${parent.absolutePath}")
        }
        val temp = File(parent, target.name + ".tmp")
        RandomAccessFile(temp, "rw").use { file ->
            file.setLength(0)
            file.write(bytes)
            file.fd.sync()
        }
        if (!temp.renameTo(target)) {
            // Fall back to a direct write only if rename is unsupported (some
            // FUSE-backed external dirs); the content is still correct.
            target.writeBytes(bytes)
            temp.delete()
        }
    }
}
