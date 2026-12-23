package com.muyun.miao.core.dev

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.StringReader

/** v0.1.84：容器输出限幅读取/累加与时区 POSIX 转换单元测试（低内存/低功耗优化回归）。 */
class BoundedStreamTest {
    @Test
    fun boundedLineReader_readsNormalAndTruncatesLongLine() {
        val longLine = "x".repeat(1000)
        val reader = BoundedLineReader(StringReader("first\r\nsecond\n$longLine\r\nlast"), maxChars = 100)
        val l1 = reader.readLine()!!
        assertEquals("first", l1.text)
        assertFalse(l1.truncated)
        val l2 = reader.readLine()!!
        assertEquals("second", l2.text)
        val l3 = reader.readLine()!!
        assertEquals(100, l3.text.length)
        assertTrue(l3.truncated)
        val l4 = reader.readLine()!!
        assertEquals("last", l4.text)
        assertFalse(l4.truncated)
        assertNull(reader.readLine())
        reader.close()
    }

    @Test
    fun boundedLineReader_emptyInputReturnsNull() {
        val reader = BoundedLineReader(StringReader(""), maxChars = 10)
        assertNull(reader.readLine())
        reader.close()
    }

    @Test
    fun boundedOutput_keepsHeadTailAndOmitsMiddle() {
        val out = BoundedOutput(headLimit = 10, tailLimit = 10)
        out.append("HEAD012345")
        out.append("M".repeat(500))
        out.append("TAIL678901")
        assertTrue(out.truncated)
        assertEquals(520L, out.totalChars)
        val built = out.build()
        assertTrue(built.startsWith("HEAD012345"))
        assertTrue(built.endsWith("TAIL678901"))
        assertTrue(built.contains("已省略中间"))
    }

    @Test
    fun boundedOutput_smallOutputIsExact() {
        val out = BoundedOutput(headLimit = 100, tailLimit = 100)
        out.append("hello\n")
        out.append("world\n")
        assertFalse(out.truncated)
        assertEquals("hello\nworld\n", out.build())
        assertEquals(12L, out.totalChars)
    }

    @Test
    fun posixTimeZoneFor_matchesDeviceOffset() {
        assertEquals("UTC0", posixTimeZoneFor(0))
        assertEquals("<UTC+8>-8", posixTimeZoneFor(480))
        assertEquals("<UTC+5>-5:30", posixTimeZoneFor(330))
        assertEquals("<UTC-5>+5", posixTimeZoneFor(-300))
        assertEquals("<UTC-3>+3:30", posixTimeZoneFor(-210))
    }
}
