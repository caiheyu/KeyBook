package com.github.caiheyu.keybook.feature.icon

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class IcoDibDecoderTest {
    @Test
    fun decodes4BitPaletteDibWithAndMaskLikeMicrosoftFavicon() {
        // 2x2 4-bit palette DIB (bottom-up), clrUsed=0 -> 16-color palette
        // Top row (y=0, sourceY=1): pixel(0,0)=color#1 (#F25022), pixel(1,0)=color#2 (#7FBA00)
        // Bottom row (y=1, sourceY=0): pixel(0,1)=color#3 (#00A4EF), pixel(1,1)=masked transparent
        val palette = Array(16) { intArrayOf(0, 0, 0) }
        palette[1] = intArrayOf(0xF2, 0x50, 0x22)
        palette[2] = intArrayOf(0x7F, 0xBA, 0x00)
        palette[3] = intArrayOf(0x00, 0xA4, 0xEF)
        palette[4] = intArrayOf(0xFF, 0xB9, 0x00)

        // Each row is padded to 4 bytes
        val xorRows = byteArrayOf(
            // sourceY = 0 (bottom): idx 3 (high nibble), idx 4 (low nibble)
            0x34, 0x00, 0x00, 0x00,
            // sourceY = 1 (top): idx 1 (high nibble), idx 2 (low nibble)
            0x12, 0x00, 0x00, 0x00,
        )
        // AND mask: MSB-first per row, padded to 4 bytes
        // sourceY = 0 (bottom): x=0 opaque (0), x=1 transparent (1) -> 0b0100_0000 = 0x40
        // sourceY = 1 (top): both opaque -> 0x00
        val andRows = byteArrayOf(
            0x40, 0x00, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00,
        )

        val dib = buildDib(
            width = 2,
            height = 2,
            bits = 4,
            palette = palette,
            xorRows = xorRows,
            andRows = andRows,
        )

        val pixels = IconNormalizer.decodeIcoDibPixels(dib, expectedWidth = 2, expectedHeight = 2)

        assertArrayEquals(
            intArrayOf(
                0xFFF25022.toInt(),
                0xFF7FBA00.toInt(),
                0xFF00A4EF.toInt(),
                0x00000000,
            ),
            pixels,
        )
    }

    @Test
    fun decodes1BitAnd8BitPaletteDibsWithAndMask() {
        val dib1 = buildDib(
            width = 2,
            height = 1,
            bits = 1,
            palette = arrayOf(intArrayOf(0x10, 0x20, 0x30), intArrayOf(0xAA, 0xBB, 0xCC)),
            // x=0 -> bit 0, x=1 -> bit 1 => 0b0100_0000 = 0x40
            xorRows = byteArrayOf(0x40, 0x00, 0x00, 0x00),
            andRows = byteArrayOf(0x00, 0x00, 0x00, 0x00),
        )
        assertArrayEquals(
            intArrayOf(0xFF102030.toInt(), 0xFFAABBCC.toInt()),
            IconNormalizer.decodeIcoDibPixels(dib1, 2, 1),
        )

        val palette8 = Array(256) { intArrayOf(0, 0, 0) }
        palette8[7] = intArrayOf(0x11, 0x22, 0x33)
        palette8[200] = intArrayOf(0x44, 0x55, 0x66)
        val dib8 = buildDib(
            width = 2,
            height = 1,
            bits = 8,
            palette = palette8,
            xorRows = byteArrayOf(7, 200.toByte(), 0, 0),
            // x=0 transparent (bit 7 = 1 -> 0x80), x=1 opaque
            andRows = byteArrayOf(0x80.toByte(), 0, 0, 0),
        )
        assertArrayEquals(
            intArrayOf(0x00000000, 0xFF445566.toInt()),
            IconNormalizer.decodeIcoDibPixels(dib8, 2, 1),
        )
    }

    @Test
    fun decodes24BitDibWithRowPaddingAndAndMask() {
        // 3x1 24-bit: 3*3 = 9 bytes + 3 bytes padding = 12 bytes
        val xorRows = byteArrayOf(
            // BGR for x=0 (#FF0000), x=1 (#00FF00), x=2 (#0000FF)
            0x00, 0x00, 0xFF.toByte(),
            0x00, 0xFF.toByte(), 0x00,
            0xFF.toByte(), 0x00, 0x00,
            0x00, 0x00, 0x00,
        )
        // x=1 masked transparent -> 0b0100_0000 = 0x40
        val andRows = byteArrayOf(0x40, 0x00, 0x00, 0x00)
        val dib = buildDib(width = 3, height = 1, bits = 24, palette = emptyArray(), xorRows = xorRows, andRows = andRows)

        val pixels = IconNormalizer.decodeIcoDibPixels(dib, 3, 1)

        assertArrayEquals(
            intArrayOf(0xFFFF0000.toInt(), 0x00000000, 0xFF0000FF.toInt()),
            pixels,
        )
    }

    @Test
    fun decodes32BitDibWithZeroAlphaFallbackToAndMask() {
        val xorRows = byteArrayOf(
            // x=0: #123456 with alpha=0, x=1: #654321 with alpha=0
            0x56, 0x34, 0x12, 0x00,
            0x21, 0x43, 0x65, 0x00,
        )
        // x=0 opaque, x=1 transparent -> 0x40
        val andRows = byteArrayOf(0x40, 0x00, 0x00, 0x00)
        val dib = buildDib(width = 2, height = 1, bits = 32, palette = emptyArray(), xorRows = xorRows, andRows = andRows)

        val pixels = IconNormalizer.decodeIcoDibPixels(dib, 2, 1)

        assertEquals(0xFF123456.toInt(), pixels[0])
        assertEquals(0x00000000, pixels[1])
    }

    private fun buildDib(
        width: Int,
        height: Int,
        bits: Int,
        palette: Array<IntArray>,
        xorRows: ByteArray,
        andRows: ByteArray,
    ): ByteArray {
        val total = 40 + palette.size * 4 + xorRows.size + andRows.size
        return ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN).apply {
            putInt(40)
            putInt(width)
            putInt(height * 2)
            putShort(1)
            putShort(bits.toShort())
            putInt(0)
            putInt(xorRows.size + andRows.size)
            putInt(0)
            putInt(0)
            putInt(0)
            putInt(0)
            palette.forEach { rgb ->
                put(rgb[2].toByte())
                put(rgb[1].toByte())
                put(rgb[0].toByte())
                put(0)
            }
            put(xorRows)
            put(andRows)
        }.array()
    }
}
