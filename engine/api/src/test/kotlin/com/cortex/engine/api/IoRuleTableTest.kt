package com.cortex.engine.api

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IoRuleTableTest {

    @Test
    fun `exact rule does not capture subpaths`() {
        val table = IoRuleTable()
        table.add("/data/app/demo", "/root/data/app/demo", flags = 0)

        assertEquals("/root/data/app/demo", table.translate("/data/app/demo"))
        assertEquals("/data/app/demo/files", table.translate("/data/app/demo/files"))
    }

    @Test
    fun `recursive rule respects the path boundary`() {
        val table = IoRuleTable()
        table.add("/sdcard", "/root/storage", flags = IIoPolicy.FLAG_RECURSIVE)

        assertEquals("/root/storage", table.translate("/sdcard"))
        assertEquals("/root/storage/photo.jpg", table.translate("/sdcard/photo.jpg"))
        // The bug this engine previously shipped: a bare string prefix turned
        // /sdcard2 into /root/storage2.
        assertEquals("/sdcard2", table.translate("/sdcard2"))
    }

    @Test
    fun `longest prefix wins`() {
        val table = IoRuleTable()
        table.add("/data/user/0/demo", "/root/user", flags = IIoPolicy.FLAG_RECURSIVE)
        table.add("/data/user/0/demo/files", "/root/files", flags = IIoPolicy.FLAG_RECURSIVE)

        assertEquals("/root/user/databases", table.translate("/data/user/0/demo/databases"))
        assertEquals("/root/files/a.txt", table.translate("/data/user/0/demo/files/a.txt"))
    }

    @Test
    fun `deny rule reports denial and does not rewrite`() {
        val table = IoRuleTable()
        table.add("/data/local/tmp", "/nowhere", flags = IIoPolicy.FLAG_RECURSIVE or IIoPolicy.FLAG_DENY)

        assertTrue(table.isDenied("/data/local/tmp"))
        assertTrue(table.isDenied("/data/local/tmp/x"))
        assertEquals("/data/local/tmp/x", table.translate("/data/local/tmp/x"))
    }

    @Test
    fun `a deeper allow overrides a broader deny`() {
        val table = IoRuleTable()
        table.add("/data", "/denied", flags = IIoPolicy.FLAG_RECURSIVE or IIoPolicy.FLAG_DENY)
        table.add("/data/app/demo", "/root/app", flags = IIoPolicy.FLAG_RECURSIVE)

        assertTrue(table.isDenied("/data/local/tmp"))
        assertFalse(table.isDenied("/data/app/demo/base.apk"))
        assertEquals("/root/app/base.apk", table.translate("/data/app/demo/base.apk"))
    }

    @Test
    fun `rules are uid scoped`() {
        val table = IoRuleTable()
        table.add("/data/user/0/a", "/root/a", uid = 10100, flags = IIoPolicy.FLAG_RECURSIVE)

        assertEquals("/root/a/files", table.translate("/data/user/0/a/files", uid = 10100))
        assertEquals("/data/user/0/a/files", table.translate("/data/user/0/a/files", uid = 10101))
        // UID_ANY is visible to everyone.
        table.add("/sdcard", "/root/sd", uid = IIoPolicy.UID_ANY, flags = IIoPolicy.FLAG_RECURSIVE)
        assertEquals("/root/sd", table.translate("/sdcard", uid = 10101))
    }

    @Test
    fun `trailing slashes are normalized`() {
        val table = IoRuleTable()
        table.add("/data/user/0/demo/", "/root/user", flags = IIoPolicy.FLAG_RECURSIVE)

        assertEquals("/root/user/files", table.translate("/data/user/0/demo/files"))
        assertTrue(table.remove("/data/user/0/demo", uid = IIoPolicy.UID_ANY))
        assertEquals(0, table.size())
    }

    @Test
    fun `remove only clears the matching uid`() {
        val table = IoRuleTable()
        table.add("/a", "/b", uid = 1, flags = IIoPolicy.FLAG_RECURSIVE)
        table.add("/a", "/c", uid = 2, flags = IIoPolicy.FLAG_RECURSIVE)

        assertTrue(table.remove("/a", uid = 1))
        assertFalse(table.remove("/a", uid = 1))
        assertEquals("/c/x", table.translate("/a/x", uid = 2))
        assertEquals(1, table.size())
    }

    @Test
    fun `replace under the same source keeps one rule`() {
        val table = IoRuleTable()
        table.add("/a", "/b", flags = IIoPolicy.FLAG_RECURSIVE)
        table.add("/a", "/d", flags = IIoPolicy.FLAG_RECURSIVE)

        assertEquals(1, table.size())
        assertEquals("/d/x", table.translate("/a/x"))
    }

    @Test
    fun `relative sources are rejected`() {
        val table = IoRuleTable()
        try {
            table.add("data/app", "/root")
            throw AssertionError("expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // rules must be absolute, otherwise a relative path resolves
            // against whatever the process cwd happens to be
        }
    }
}
