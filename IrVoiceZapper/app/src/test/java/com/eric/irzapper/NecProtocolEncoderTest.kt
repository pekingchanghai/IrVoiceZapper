package com.eric.irzapper

import com.eric.irzapper.ir.NecProtocolEncoder
import org.junit.Assert.assertEquals
import org.junit.Test

class NecProtocolEncoderTest {

    private fun bitsOf(pattern: IntArray): List<Int> =
        (0 until 32).map { i -> if (pattern[2 + i * 2 + 1] == NecProtocolEncoder.ONE_SPACE) 1 else 0 }

    private fun byteOf(bits: List<Int>, start: Int): Int =
        (0 until 8).fold(0) { acc, i -> acc or (bits[start + i] shl i) }

    @Test
    fun `standard nec frame has 67 pulses and correct header`() {
        val p = NecProtocolEncoder.encode(0x3A, 0x66)
        assertEquals(2 + 32 * 2 + 1, p.size)
        assertEquals(9000, p[0])
        assertEquals(4500, p[1])
        assertEquals(560, p[p.size - 1])
        for (i in 0 until 32) assertEquals(560, p[2 + i * 2])
    }

    @Test
    fun `bytes are sent lsb first with inversions`() {
        val p = NecProtocolEncoder.encode(0x3A, 0x66)
        val bits = bitsOf(p)
        assertEquals(0x3A, byteOf(bits, 0))
        assertEquals(0x3A.inv() and 0xFF, byteOf(bits, 8))
        assertEquals(0x66, byteOf(bits, 16))
        assertEquals(0x66.inv() and 0xFF, byteOf(bits, 24))
    }

    @Test
    fun `extended nec uses 16 bit address without address inversion`() {
        val p = NecProtocolEncoder.encode(0x1234, 0x66)
        val bits = bitsOf(p)
        assertEquals(0x34, byteOf(bits, 0))
        assertEquals(0x12, byteOf(bits, 8))
        assertEquals(0x66, byteOf(bits, 16))
        assertEquals(0x99, byteOf(bits, 24))
    }

    @Test
    fun `hex byte string matches standard nec frame`() {
        // 0x3A -> ~0x3A=0xC5, 0x66 -> ~0x66=0x99
        assertEquals("3A C5 66 99", NecProtocolEncoder.hexBytes(0x3A, 0x66))
    }

    @Test
    fun `pulse summary keeps first values and total count`() {
        val p = NecProtocolEncoder.encode(0x3A, 0x66)
        val s = NecProtocolEncoder.pulseSummary(p)
        assertEquals(true, s.startsWith("9000,4500,560,"))
        assertEquals(true, s.contains("共 67 项"))
    }
}
