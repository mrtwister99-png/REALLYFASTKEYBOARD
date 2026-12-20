package cz.reallyfast

/**
 * Minimalni generator QR kodu (bajtovy rezim, oprava chyb L, verze 1-40) bez knihoven.
 * Slouzi ke sdileni kodu klavesnice: kamarad ho nacte fotoaparatem telefonu.
 */
class QrMatrix(val size: Int, private val dark: BooleanArray) {
    fun get(x: Int, y: Int): Boolean = x in 0 until size && y in 0 until size && dark[y * size + x]
}

object QrCode {
    // Tabulky pro uroven L, index = verze (0 se nepouziva).
    private val ECC_PER_BLOCK = intArrayOf(
        -1, 7, 10, 15, 20, 26, 18, 20, 24, 30, 18, 20, 24, 26, 30, 22, 24, 28, 30, 28, 28, 28, 28, 30, 30, 26, 28, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30, 30,
    )
    private val BLOCKS = intArrayOf(
        -1, 1, 1, 1, 1, 1, 2, 2, 2, 2, 4, 4, 4, 4, 4, 6, 6, 6, 6, 7, 8, 8, 9, 9, 10, 12, 12, 12, 13, 14, 15, 16, 17, 18, 19, 19, 20, 21, 22, 24, 25,
    )

    private fun rawModules(ver: Int): Int {
        var r = (16 * ver + 128) * ver + 64
        if (ver >= 2) {
            val n = ver / 7 + 2
            r -= (25 * n - 10) * n - 55
            if (ver >= 7) r -= 36
        }
        return r
    }

    private fun dataCodewords(ver: Int) = rawModules(ver) / 8 - ECC_PER_BLOCK[ver] * BLOCKS[ver]

    /** Nejvyssi pocet bajtu, ktery se do kodu vejde. */
    const val MAX_BYTES = 2953

    /** QR kod pro bajty `data`; null, kdyz se nevejdou. */
    fun encode(data: ByteArray): QrMatrix? {
        var ver = 1
        while (true) {
            if (ver > 40) return null
            val countBits = if (ver <= 9) 8 else 16
            if (4 + countBits + 8 * data.size <= dataCodewords(ver) * 8) break
            ver++
        }
        val countBits = if (ver <= 9) 8 else 16
        val bits = ArrayList<Boolean>()
        fun put(v: Int, n: Int) {
            for (i in n - 1 downTo 0) bits.add(((v ushr i) and 1) != 0)
        }
        put(4, 4)
        put(data.size, countBits)
        for (b in data) put(b.toInt() and 0xFF, 8)
        val cap = dataCodewords(ver) * 8
        put(0, minOf(4, cap - bits.size))
        while (bits.size % 8 != 0) bits.add(false)
        var pad = 0xEC
        while (bits.size < cap) {
            put(pad, 8)
            pad = pad xor (0xEC xor 0x11)
        }
        val cw = ByteArray(cap / 8)
        for (i in bits.indices) if (bits[i]) cw[i ushr 3] = (cw[i ushr 3].toInt() or (1 shl (7 - (i and 7)))).toByte()
        return build(ver, interleave(ver, cw))
    }

    // --- Reed-Solomon

    private fun mul(x: Int, y: Int): Int {
        var z = 0
        for (i in 7 downTo 0) {
            z = (z shl 1) xor ((z ushr 7) * 0x11D)
            z = z xor (((y ushr i) and 1) * x)
        }
        return z
    }

    private fun divisor(degree: Int): IntArray {
        val r = IntArray(degree)
        r[degree - 1] = 1
        var root = 1
        repeat(degree) {
            for (j in 0 until degree) {
                r[j] = mul(r[j], root)
                if (j + 1 < degree) r[j] = r[j] xor r[j + 1]
            }
            root = mul(root, 2)
        }
        return r
    }

    private fun remainder(data: IntArray, div: IntArray): IntArray {
        val r = IntArray(div.size)
        for (b in data) {
            val f = b xor r[0]
            for (i in 0 until r.size - 1) r[i] = r[i + 1]
            r[r.size - 1] = 0
            for (i in r.indices) r[i] = r[i] xor mul(div[i], f)
        }
        return r
    }

    private fun interleave(ver: Int, data: ByteArray): IntArray {
        val nb = BLOCKS[ver]
        val eccLen = ECC_PER_BLOCK[ver]
        val raw = rawModules(ver) / 8
        val shortCount = nb - raw % nb
        val shortLen = raw / nb
        val div = divisor(eccLen)
        val blocks = ArrayList<IntArray>()
        var k = 0
        for (i in 0 until nb) {
            val len = shortLen - eccLen + (if (i < shortCount) 0 else 1)
            val dat = IntArray(len) { data[k + it].toInt() and 0xFF }
            k += len
            val ecc = remainder(dat, div)
            val block = IntArray(shortLen + 1)
            // Kratsi bloky maji na konci dat vynechane misto, aby se dalo proplest.
            for (j in 0 until len) block[j] = dat[j]
            for (j in ecc.indices) block[shortLen + 1 - eccLen + j] = ecc[j]
            blocks.add(block)
        }
        val out = IntArray(raw)
        var o = 0
        for (i in 0..shortLen) {
            for (j in 0 until nb) {
                if (i != shortLen - eccLen || j >= shortCount) out[o++] = blocks[j][i]
            }
        }
        return out
    }

    // --- kresleni

    private fun build(ver: Int, codewords: IntArray): QrMatrix {
        val size = ver * 4 + 17
        val m = BooleanArray(size * size)
        val fn = BooleanArray(size * size)
        fun set(x: Int, y: Int, d: Boolean) {
            m[y * size + x] = d
            fn[y * size + x] = true
        }
        for (i in 0 until size) {
            set(6, i, i % 2 == 0)
            set(i, 6, i % 2 == 0)
        }
        fun finder(cx: Int, cy: Int) {
            for (dy in -4..4) for (dx in -4..4) {
                val d = maxOf(Math.abs(dx), Math.abs(dy))
                val x = cx + dx
                val y = cy + dy
                if (x in 0 until size && y in 0 until size) set(x, y, d != 2 && d != 4)
            }
        }
        finder(3, 3)
        finder(size - 4, 3)
        finder(3, size - 4)
        val pos = alignPositions(ver, size)
        for (i in pos.indices) for (j in pos.indices) {
            if ((i == 0 && j == 0) || (i == 0 && j == pos.size - 1) || (i == pos.size - 1 && j == 0)) continue
            for (dy in -2..2) for (dx in -2..2) set(pos[i] + dx, pos[j] + dy, maxOf(Math.abs(dx), Math.abs(dy)) != 1)
        }
        formatBits(0, size, ::set)
        if (ver >= 7) {
            var rem = ver
            repeat(12) { rem = (rem shl 1) xor ((rem ushr 11) * 0x1F25) }
            val bits = (ver shl 12) or rem
            for (i in 0 until 18) {
                val c = ((bits ushr i) and 1) != 0
                val a = size - 11 + i % 3
                val b = i / 3
                set(a, b, c)
                set(b, a, c)
            }
        }
        // data
        var idx = 0
        val total = codewords.size * 8
        var right = size - 1
        while (right >= 1) {
            if (right == 6) right = 5
            for (vert in 0 until size) {
                for (j in 0..1) {
                    val x = right - j
                    val upward = ((right + 1) and 2) == 0
                    val y = if (upward) size - 1 - vert else vert
                    if (!fn[y * size + x] && idx < total) {
                        m[y * size + x] = ((codewords[idx ushr 3] ushr (7 - (idx and 7))) and 1) != 0
                        idx++
                    }
                }
            }
            right -= 2
        }
        var best = 0
        var bestPenalty = Int.MAX_VALUE
        for (mask in 0 until 8) {
            applyMask(m, fn, size, mask)
            formatBits(mask, size) { x, y, d -> m[y * size + x] = d }
            val p = penalty(m, size)
            if (p < bestPenalty) {
                bestPenalty = p
                best = mask
            }
            applyMask(m, fn, size, mask)
        }
        applyMask(m, fn, size, best)
        formatBits(best, size) { x, y, d -> m[y * size + x] = d }
        return QrMatrix(size, m)
    }

    private fun alignPositions(ver: Int, size: Int): IntArray {
        if (ver == 1) return IntArray(0)
        val n = ver / 7 + 2
        val step = if (ver == 32) 26 else (ver * 4 + n * 2 + 1) / (n * 2 - 2) * 2
        val r = IntArray(n)
        r[0] = 6
        var p = size - 7
        for (i in n - 1 downTo 1) {
            r[i] = p
            p -= step
        }
        return r
    }

    private fun formatBits(mask: Int, size: Int, set: (Int, Int, Boolean) -> Unit) {
        val data = (1 shl 3) or mask // uroven L = 1
        var rem = data
        repeat(10) { rem = (rem shl 1) xor ((rem ushr 9) * 0x537) }
        val bits = ((data shl 10) or rem) xor 0x5412
        fun bit(i: Int) = ((bits ushr i) and 1) != 0
        for (i in 0..5) set(8, i, bit(i))
        set(8, 7, bit(6))
        set(8, 8, bit(7))
        set(7, 8, bit(8))
        for (i in 9..14) set(14 - i, 8, bit(i))
        for (i in 0..7) set(size - 1 - i, 8, bit(i))
        for (i in 8..14) set(8, size - 15 + i, bit(i))
        set(8, size - 8, true)
    }

    private fun applyMask(m: BooleanArray, fn: BooleanArray, size: Int, mask: Int) {
        for (y in 0 until size) for (x in 0 until size) {
            val inv = when (mask) {
                0 -> (x + y) % 2 == 0
                1 -> y % 2 == 0
                2 -> x % 3 == 0
                3 -> (x + y) % 3 == 0
                4 -> (x / 3 + y / 2) % 2 == 0
                5 -> x * y % 2 + x * y % 3 == 0
                6 -> (x * y % 2 + x * y % 3) % 2 == 0
                else -> ((x + y) % 2 + x * y % 3) % 2 == 0
            }
            if (inv && !fn[y * size + x]) m[y * size + x] = !m[y * size + x]
        }
    }

    /** Zjednoduseny trest masky: dlouhe stejnobarevne rady, bloky 2x2 a pomer tmavych modulu. */
    private fun penalty(m: BooleanArray, size: Int): Int {
        var p = 0
        for (pass in 0..1) {
            for (a in 0 until size) {
                var run = 1
                for (b in 1 until size) {
                    val cur = if (pass == 0) m[a * size + b] else m[b * size + a]
                    val prev = if (pass == 0) m[a * size + b - 1] else m[(b - 1) * size + a]
                    if (cur == prev) {
                        run++
                        if (run == 5) p += 3 else if (run > 5) p++
                    } else {
                        run = 1
                    }
                }
            }
        }
        var dark = 0
        for (y in 0 until size) for (x in 0 until size) {
            if (m[y * size + x]) dark++
            if (x + 1 < size && y + 1 < size) {
                val c = m[y * size + x]
                if (c == m[y * size + x + 1] && c == m[(y + 1) * size + x] && c == m[(y + 1) * size + x + 1]) p += 3
            }
        }
        val total = size * size
        p += (Math.abs(dark * 20 - total * 10) + total - 1) / total * 10 - 10
        return p
    }
}
