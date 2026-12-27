package com.cortex.engine

import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/**
 * First usable per-session workspace slice (Phase 06, Master Architecture §11).
 *
 * This is deliberately small and tangible: UTF-8 text files under an
 * app-private root owned by the :engine process, one namespace per session.
 * Virtual paths are normalized here and can never escape that namespace.
 * Writes go to a temporary sibling first and are renamed into place, so a
 * reader never observes a half-written file. This is not the complete VFS
 * (no guest API, symlinks, directories-as-entries, or binary files yet).
 */
class SessionFileStore(
    root: File,
    initialQuotaBytes: Long = DEFAULT_QUOTA_BYTES,
) {
    class Failure(val status: Int) :
        Exception("session file operation failed: ${VortexErrorCodes.name(status)}")

    data class Entry(val path: String, val sizeBytes: Long)

    private val rootDir: File = root.canonicalFile

    @Volatile
    private var quotaBytes: Long = initialQuotaBytes.coerceAtLeast(0)

    @Synchronized
    fun setQuotaBytes(value: Long) {
        quotaBytes = value.coerceAtLeast(0)
    }

    @Synchronized
    fun write(sessionId: String, path: String, content: String): Entry {
        val normalized = normalizeVirtualPath(path)
        val target = resolve(sessionId, normalized)
        if (target.isDirectory) {
            throw Failure(VortexErrorCodes.INVALID_ARGUMENT)
        }

        val bytes = content.toByteArray(Charsets.UTF_8)
        checkQuotaLocked(sessionId, target, bytes.size.toLong())

        val parent = target.parentFile
            ?: throw Failure(VortexErrorCodes.INTERNAL)
        if (!parent.isDirectory && !parent.mkdirs() && !parent.isDirectory) {
            throw Failure(VortexErrorCodes.INTERNAL)
        }

        val temp = File(parent, TEMP_PREFIX + UUID.randomUUID().toString())
        try {
            FileOutputStream(temp).use { out ->
                out.write(bytes)
                out.flush()
                out.channel.force(true)
            }
            if (!temp.renameTo(target)) {
                throw Failure(VortexErrorCodes.INTERNAL)
            }
        } catch (e: Failure) {
            runCatching { temp.delete() }
            throw e
        } catch (t: Throwable) {
            runCatching { temp.delete() }
            throw Failure(VortexErrorCodes.INTERNAL)
        }
        return Entry(normalized, bytes.size.toLong())
    }

    @Synchronized
    fun read(sessionId: String, path: String): String {
        val normalized = normalizeVirtualPath(path)
        val file = resolve(sessionId, normalized)
        if (!file.isFile) {
            throw Failure(VortexErrorCodes.NOT_FOUND)
        }
        if (file.length() > MAX_READ_BYTES) {
            throw Failure(VortexErrorCodes.CAPACITY_EXCEEDED)
        }
        return try {
            file.readBytes().toString(Charsets.UTF_8)
        } catch (e: Failure) {
            throw e
        } catch (t: Throwable) {
            throw Failure(VortexErrorCodes.INTERNAL)
        }
    }

    @Synchronized
    fun list(sessionId: String): List<Entry> {
        val namespace = namespaceRoot(sessionId)
        if (!namespace.isDirectory) return emptyList()
        return try {
            namespace.walkTopDown()
                .filter { it.isFile && !it.name.startsWith(TEMP_PREFIX) }
                .map { file ->
                    Entry(
                        path = file.toRelativeString(namespace)
                            .replace(File.separatorChar, '/'),
                        sizeBytes = file.length(),
                    )
                }
                .sortedBy { it.path }
                .toList()
        } catch (t: Throwable) {
            throw Failure(VortexErrorCodes.INTERNAL)
        }
    }

    @Synchronized
    fun delete(sessionId: String, path: String): Entry {
        val normalized = normalizeVirtualPath(path)
        val file = resolve(sessionId, normalized)
        if (!file.isFile) {
            throw Failure(VortexErrorCodes.NOT_FOUND)
        }
        val size = file.length()
        return try {
            if (!file.delete()) throw Failure(VortexErrorCodes.INTERNAL)
            Entry(normalized, size)
        } catch (e: Failure) {
            throw e
        } catch (t: Throwable) {
            throw Failure(VortexErrorCodes.INTERNAL)
        }
    }

    fun normalizeVirtualPath(path: String): String {
        if (path.isBlank() || path.contains('\u0000')) {
            throw Failure(VortexErrorCodes.INVALID_ARGUMENT)
        }
        val segments = mutableListOf<String>()
        for (raw in path.replace('\\', '/').split('/')) {
            when (raw) {
                "", "." -> Unit
                ".." -> throw Failure(VortexErrorCodes.INVALID_ARGUMENT)
                else -> {
                    if (raw.length > MAX_SEGMENT_LENGTH ||
                        raw.any { it.code < 0x20 || it.code == 0x7f }
                    ) {
                        throw Failure(VortexErrorCodes.INVALID_ARGUMENT)
                    }
                    segments += raw
                }
            }
        }
        if (segments.isEmpty()) {
            throw Failure(VortexErrorCodes.INVALID_ARGUMENT)
        }
        val normalized = segments.joinToString("/")
        if (normalized.length > MAX_PATH_LENGTH) {
            throw Failure(VortexErrorCodes.INVALID_ARGUMENT)
        }
        return normalized
    }

    private fun resolve(sessionId: String, path: String): File {
        val normalized = normalizeVirtualPath(path)
        val namespace = namespaceRoot(sessionId)
        val target = File(namespace, normalized).canonicalFile
        val namespacePath = namespace.canonicalFile.path
        if (target.path != namespacePath &&
            !target.path.startsWith(namespacePath + File.separator)
        ) {
            throw Failure(VortexErrorCodes.INVALID_ARGUMENT)
        }
        return target
    }

    private fun namespaceRoot(sessionId: String): File {
        ensureRoot()
        val hex = sessionId.toByteArray(Charsets.UTF_8)
            .joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
        return File(rootDir, "s-$hex").canonicalFile
    }

    private fun checkQuotaLocked(sessionId: String, target: File, incomingBytes: Long) {
        if (quotaBytes <= 0) return
        val namespace = namespaceRoot(sessionId)
        val existingBytes = if (target.isFile) target.length() else 0L
        val projected = totalBytesLocked(namespace) - existingBytes + incomingBytes
        if (projected > quotaBytes) {
            throw Failure(VortexErrorCodes.CAPACITY_EXCEEDED)
        }
    }

    private fun totalBytesLocked(namespace: File): Long {
        if (!namespace.isDirectory) return 0L
        return namespace.walkTopDown()
            .filter { it.isFile && !it.name.startsWith(TEMP_PREFIX) }
            .sumOf { it.length() }
    }

    private fun ensureRoot() {
        if (!rootDir.isDirectory && !rootDir.mkdirs() && !rootDir.isDirectory) {
            throw Failure(VortexErrorCodes.INTERNAL)
        }
    }

    companion object {
        const val DEFAULT_QUOTA_BYTES = 2L * 1024 * 1024
        const val MAX_READ_BYTES = 2L * 1024 * 1024
        private const val MAX_SEGMENT_LENGTH = 128
        private const val MAX_PATH_LENGTH = 512
        private const val TEMP_PREFIX = ".cortex-tmp-"
    }
}
