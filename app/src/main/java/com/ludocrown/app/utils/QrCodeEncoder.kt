package com.ludocrown.app.utils

/**
 * Pure-Kotlin ISO/IEC 18004 QR Code Generator (Byte Mode, Error Correction Level L, Versions 1..10).
 * Supports up to 271 UTF-8 bytes — renders genuine scannable Indian UPI QR codes for GPay/PhonePe/Paytm/BHIM!
 */
object QrCodeEncoder {
    // Version specs for ECC Level L (versions 1..10):
    // totalDataCodewords, ecCodewordsPerBlock, group1Blocks, group1Data, group2Blocks, group2Data
    private data class VerSpec(
        val version: Int,
        val totalData: Int,
        val ecPerBlock: Int,
        val g1Blocks: Int,
        val g1Data: Int,
        val g2Blocks: Int,
        val g2Data: Int,
        val alignCenters: IntArray
    )

    private val SPECS = listOf(
        VerSpec(1, 19, 7, 1, 19, 0, 0, intArrayOf()),
        VerSpec(2, 34, 10, 1, 34, 0, 0, intArrayOf(6, 18)),
        VerSpec(3, 55, 15, 1, 55, 0, 0, intArrayOf(6, 22)),
        VerSpec(4, 80, 20, 1, 80, 0, 0, intArrayOf(6, 26)),
        VerSpec(5, 108, 26, 1, 108, 0, 0, intArrayOf(6, 30)),
        VerSpec(6, 136, 18, 2, 68, 0, 0, intArrayOf(6, 34)),
        VerSpec(7, 156, 20, 2, 78, 0, 0, intArrayOf(6, 22, 38)),
        VerSpec(8, 194, 24, 2, 97, 0, 0, intArrayOf(6, 24, 42)),
        VerSpec(9, 232, 30, 2, 116, 0, 0, intArrayOf(6, 26, 46)),
        VerSpec(10, 274, 18, 2, 68, 2, 69, intArrayOf(6, 28, 50))
    )

    fun encode(text: String): Array<BooleanArray> {
        val rawBytes = text.toByteArray(Charsets.UTF_8)
        // Byte mode overhead: 4-bit mode (0100) + 8-bit count (v1-9) or 16-bit count (v10+)
        val spec = SPECS.firstOrNull { sp ->
            val countBits = if (sp.version < 10) 8 else 16
            val neededBits = 4 + countBits + rawBytes.size * 8
            neededBits <= sp.totalData * 8
        } ?: SPECS.last()

        val maxBytes = spec.totalData - (if (spec.version < 10) 2 else 3)
        val dataBytes = if (rawBytes.size > maxBytes) rawBytes.copyOf(maxBytes) else rawBytes

        val bits = ArrayList<Int>(spec.totalData * 8)
        fun pushBits(value: Int, count: Int) {
            for (i in (count - 1) downTo 0) bits.add((value ushr i) and 1)
        }

        // Mode indicator: Byte = 0100
        pushBits(0b0100, 4)
        pushBits(dataBytes.size, if (spec.version < 10) 8 else 16)
        for (b in dataBytes) pushBits(b.toInt() and 0xFF, 8)

        val capacityBits = spec.totalData * 8
        // Terminator up to 4 zero bits
        val term = minOf(4, capacityBits - bits.size)
        repeat(term) { bits.add(0) }
        while (bits.size % 8 != 0) bits.add(0)

        val codewords = IntArray(spec.totalData)
        var cwIdx = 0
        var bitPos = 0
        while (bitPos < bits.size && cwIdx < codewords.size) {
            var v = 0
            for (k in 0 until 8) v = (v shl 1) or bits[bitPos++]
            codewords[cwIdx++] = v
        }
        val pad = intArrayOf(0xEC, 0x11)
        var padIdx = 0
        while (cwIdx < codewords.size) {
            codewords[cwIdx++] = pad[padIdx++ and 1]
        }

        // Split into RS blocks & compute ECC
        val dataBlocks = ArrayList<IntArray>()
        val eccBlocks = ArrayList<IntArray>()
        val gen = rsGeneratorPoly(spec.ecPerBlock)
        var offset = 0
        repeat(spec.g1Blocks) {
            val blk = codewords.copyOfRange(offset, offset + spec.g1Data)
            offset += spec.g1Data
            dataBlocks.add(blk)
            eccBlocks.add(rsComputeRemainder(blk, gen))
        }
        repeat(spec.g2Blocks) {
            val blk = codewords.copyOfRange(offset, offset + spec.g2Data)
            offset += spec.g2Data
            dataBlocks.add(blk)
            eccBlocks.add(rsComputeRemainder(blk, gen))
        }

        // Interleave data codewords, then ECC codewords
        val finalStream = ArrayList<Int>()
        val maxDataLen = maxOf(spec.g1Data, spec.g2Data)
        for (i in 0 until maxDataLen) {
            for (blk in dataBlocks) if (i < blk.size) finalStream.add(blk[i])
        }
        for (i in 0 until spec.ecPerBlock) {
            for (ecc in eccBlocks) finalStream.add(ecc[i])
        }

        val size = 17 + spec.version * 4
        val modules = Array(size) { BooleanArray(size) }
        val isFunction = Array(size) { BooleanArray(size) }

        fun setFunc(r: Int, c: Int, dark: Boolean) {
            if (r in 0 until size && c in 0 until size) {
                modules[r][c] = dark
                isFunction[r][c] = true
            }
        }

        // Finder patterns + separators
        fun drawFinder(top: Int, left: Int) {
            for (dr in -1..7) {
                for (dc in -1..7) {
                    val r = top + dr
                    val c = left + dc
                    if (r !in 0 until size || c !in 0 until size) continue
                    val dark = dr in 0..6 && dc in 0..6 &&
                        (dr == 0 || dr == 6 || dc == 0 || dc == 6 || (dr in 2..4 && dc in 2..4))
                    setFunc(r, c, dark)
                }
            }
        }
        drawFinder(0, 0)
        drawFinder(0, size - 7)
        drawFinder(size - 7, 0)

        // Alignment patterns
        val centers = spec.alignCenters
        for (r0 in centers) {
            for (c0 in centers) {
                val overlapsFinder =
                    (r0 <= 8 && c0 <= 8) || (r0 <= 8 && c0 >= size - 9) || (r0 >= size - 9 && c0 <= 8)
                if (overlapsFinder) continue
                for (dr in -2..2) {
                    for (dc in -2..2) {
                        val dist = maxOf(kotlin.math.abs(dr), kotlin.math.abs(dc))
                        setFunc(r0 + dr, c0 + dc, dist != 1)
                    }
                }
            }
        }

        // Timing patterns
        for (i in 8 until size - 8) {
            setFunc(6, i, i % 2 == 0)
            setFunc(i, 6, i % 2 == 0)
        }

        // Reserve format info areas + Dark module
        for (i in 0..8) {
            if (i != 6) {
                isFunction[8][i] = true
                isFunction[i][8] = true
            }
        }
        for (i in 0..7) {
            isFunction[8][size - 1 - i] = true
            isFunction[size - 1 - i][8] = true
        }
        setFunc(4 * spec.version + 9, 8, true)

        // Version info for Version 7+
        if (spec.version >= 7) {
            val vBits = computeVersionBits(spec.version)
            for (i in 0 until 18) {
                val dark = ((vBits ushr i) and 1) != 0
                val a = size - 11 + (i % 3)
                val b = i / 3
                setFunc(b, a, dark)
                setFunc(a, b, dark)
            }
        }

        // Place data bits in zigzag column pairs (right to left)
        val totalBits = finalStream.size * 8
        var streamBit = 0
        var upward = true
        var col = size - 1
        while (col > 0) {
            if (col == 6) col-- // Skip vertical timing column
            for (step in 0 until size) {
                val r = if (upward) size - 1 - step else step
                for (dx in 0..1) {
                    val c = col - dx
                    if (!isFunction[r][c]) {
                        val bit = if (streamBit < totalBits) {
                            ((finalStream[streamBit ushr 3] ushr (7 - (streamBit and 7))) and 1) != 0
                        } else false
                        streamBit++
                        // Apply Mask 0: (r + c) % 2 == 0
                        modules[r][c] = if ((r + c) % 2 == 0) !bit else bit
                    }
                }
            }
            upward = !upward
            col -= 2
        }

        // Write Format Info for ECC Level L (01) + Mask 0 (000) -> 5-bit data = 0b01000
        val fmtBits = computeFormatBits(0b01, 0)
        for (i in 0..5) modules[8][i] = ((fmtBits ushr (14 - i)) and 1) != 0
        modules[8][7] = ((fmtBits ushr 8) and 1) != 0
        modules[8][8] = ((fmtBits ushr 7) and 1) != 0
        modules[7][8] = ((fmtBits ushr 6) and 1) != 0
        for (i in 0..5) modules[5 - i][8] = ((fmtBits ushr (5 - i)) and 1) != 0

        for (i in 0..7) modules[8][size - 1 - i] = ((fmtBits ushr i) and 1) != 0
        for (i in 0..6) modules[size - 1 - i][8] = ((fmtBits ushr (14 - i)) and 1) != 0

        return modules
    }

    private fun gfMul(a: Int, b: Int): Int {
        var x = a
        var y = b
        var res = 0
        repeat(8) {
            if ((y and 1) != 0) res = res xor x
            val hi = (x and 0x80) != 0
            x = (x shl 1) and 0xFF
            if (hi) x = x xor 0x1D
            y = y ushr 1
        }
        return res
    }

    private fun rsGeneratorPoly(degree: Int): IntArray {
        var poly = intArrayOf(1)
        var root = 1
        repeat(degree) {
            val next = IntArray(poly.size + 1)
            for (i in poly.indices) {
                next[i] = next[i] xor poly[i]
                next[i + 1] = next[i + 1] xor gfMul(poly[i], root)
            }
            poly = next
            root = gfMul(root, 2)
        }
        return poly
    }

    private fun rsComputeRemainder(data: IntArray, gen: IntArray): IntArray {
        val deg = gen.size - 1
        val rem = IntArray(deg)
        for (b in data) {
            val factor = b xor rem[0]
            System.arraycopy(rem, 1, rem, 0, deg - 1)
            rem[deg - 1] = 0
            for (i in 0 until deg) {
                rem[i] = rem[i] xor gfMul(gen[i + 1], factor)
            }
        }
        return rem
    }

    private fun computeFormatBits(eclBits: Int, mask: Int): Int {
        val data = (eclBits shl 3) or mask
        var rem = data shl 10
        for (i in 4 downTo 0) {
            if (((rem ushr (i + 10)) and 1) != 0) rem = rem xor (0x537 shl i)
        }
        return ((data shl 10) or rem) xor 0x5412
    }

    private fun computeVersionBits(version: Int): Int {
        var rem = version shl 12
        for (i in 5 downTo 0) {
            if (((rem ushr (i + 12)) and 1) != 0) rem = rem xor (0x1F25 shl i)
        }
        return (version shl 12) or rem
    }
}
