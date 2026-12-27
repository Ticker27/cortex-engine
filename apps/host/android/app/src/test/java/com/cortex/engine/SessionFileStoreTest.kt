package com.cortex.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import java.nio.file.Files

/** Per-session workspace slice tests: round-trip, isolation, traversal, quota. */
class SessionFileStoreTest {
    private val root = Files.createTempDirectory("cortex-session-files").toFile()
    private val store = SessionFileStore(root)

    private fun assertFailure(status: Int, block: () -> Unit) {
        try {
            block()
            fail("expected Failure($status)")
        } catch (e: SessionFileStore.Failure) {
            assertEquals(status, e.status)
        }
    }

    @Test
    fun writeReadListDeleteRoundTrip() {
        val saved = store.write("demo-session", "notes/hello.txt", "hello cortex")
        assertEquals("notes/hello.txt", saved.path)
        assertEquals(12L, saved.sizeBytes)
        assertEquals("hello cortex", store.read("demo-session", "notes/hello.txt"))
        assertEquals(
            listOf(SessionFileStore.Entry("notes/hello.txt", 12L)),
            store.list("demo-session"),
        )

        val deleted = store.delete("demo-session", "/notes/hello.txt")
        assertEquals(12L, deleted.sizeBytes)
        assertEquals(emptyList<SessionFileStore.Entry>(), store.list("demo-session"))
        assertFailure(VortexErrorCodes.NOT_FOUND) {
            store.read("demo-session", "notes/hello.txt")
        }
    }

    @Test
    fun overwriteReplacesContent() {
        store.write("s1", "a.txt", "old")
        store.write("s1", "a.txt", "new content")
        assertEquals("new content", store.read("s1", "a.txt"))
    }

    @Test
    fun sessionsAreIsolated() {
        store.write("s1", "a.txt", "one")
        store.write("s2", "a.txt", "two")
        assertEquals("one", store.read("s1", "a.txt"))
        assertEquals("two", store.read("s2", "a.txt"))
    }

    @Test
    fun traversalAndBlankPathsAreRejected() {
        assertFailure(VortexErrorCodes.INVALID_ARGUMENT) {
            store.write("s1", "../evil.txt", "x")
        }
        assertFailure(VortexErrorCodes.INVALID_ARGUMENT) {
            store.write("s1", "a/../../evil.txt", "x")
        }
        assertFailure(VortexErrorCodes.INVALID_ARGUMENT) {
            store.write("s1", "  ", "x")
        }
        assertEquals(emptyList<SessionFileStore.Entry>(), store.list("s1"))
    }

    @Test
    fun quotaRejectsWithoutClobberingExistingFile() {
        val small = SessionFileStore(root, initialQuotaBytes = 5)
        small.write("s1", "a.txt", "12345")
        assertFailure(VortexErrorCodes.CAPACITY_EXCEEDED) {
            small.write("s1", "a.txt", "123456")
        }
        assertEquals("12345", small.read("s1", "a.txt"))
        assertFailure(VortexErrorCodes.CAPACITY_EXCEEDED) {
            small.write("s1", "b.txt", "x")
        }
    }
}
