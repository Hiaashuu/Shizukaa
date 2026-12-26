package rikka.shizuku.server.util

import rikka.shizuku.server.util.ArchiveVetting.Entry
import rikka.shizuku.server.util.ArchiveVetting.Type
import java.io.InputStream

object TarReader {
    private const val BLOCK = 512
    private const val MAX_NAME_BYTES = 4096
    private const val MAX_PAX_BYTES = 64 * 1024

    private const val MAX_EMPTY_BLOCKS = 2048
    const val MAX_ENTRIES = 1_000_000

    fun read(input: InputStream, maxExpandedBytes: Long, maxEntries: Int = MAX_ENTRIES): List<Entry>? {
        val block = ByteArray(BLOCK)
        val entries = ArrayList<Entry>()
        var longName: String? = null
        var longLink = false
        var expanded = 0L
        var ended = false
        var emptyBlocks = 0
        while (true) {
            val read = readBlock(input, block)
            if (read == 0) break
            if (read != BLOCK) return null
            if (block.all { it == 0.toByte() }) {
                ended = true
                if (++emptyBlocks > MAX_EMPTY_BLOCKS) return null
                continue
            }

            if (ended) return null

            if (block[0] == 0.toByte()) return null

            if (text(block, 257, 5) != "ustar") return null
            if (!checksumMatches(block)) return null
            val size = octal(block, 124, 12, allowLeadingSpace = false) ?: return null
            when (val flag = block[156].toInt().toChar()) {
                'L' -> {
                    if (longName != null) return null
                    longName = readText(input, size, MAX_NAME_BYTES) ?: return null
                    continue
                }

                'K' -> {
                    if (longLink) return null
                    readText(input, size, MAX_NAME_BYTES) ?: return null
                    longLink = true
                    continue
                }
                'x' -> {
                    val records = readText(input, size, MAX_PAX_BYTES) ?: return null
                    if (!paxIsHarmless(records)) return null
                    continue
                }
                else -> {
                    val type = when (flag) {
                        '0', '\u0000' -> Type.FILE
                        '5' -> Type.DIRECTORY
                        '2' -> Type.SYMLINK
                        '1' -> Type.HARD_LINK

                        else -> Type.OTHER
                    }
                    if (type != Type.FILE && size != 0L) return null

                    val hasLinkTarget = longLink || block[157] != 0.toByte()
                    if (hasLinkTarget && type != Type.SYMLINK && type != Type.HARD_LINK) return null
                    longLink = false
                    val name = text(block, 0, 100)
                    val prefix = text(block, 345, 155)
                    val names = when {
                        longName != null -> listOf(longName)
                        prefix.isEmpty() -> listOf(name)

                        text(block, 257, 6) == "ustar" && block[262] == 0.toByte() -> listOf("$prefix/$name", name)
                        else -> return null
                    }
                    longName = null
                    for (n in names) {
                        if (n.isEmpty()) return null
                        entries += Entry(n, type)
                    }
                    if (entries.size > maxEntries) return null
                    expanded += size
                    if (expanded > maxExpandedBytes) return null
                    if (!skip(input, (size + BLOCK - 1) / BLOCK * BLOCK)) return null
                }
            }
        }

        return if (longName == null && !longLink) entries else null
    }

    private fun readBlock(input: InputStream, block: ByteArray): Int {
        var total = 0
        while (total < block.size) {
            val n = input.read(block, total, block.size - total)
            if (n < 0) break
            total += n
        }
        return total
    }

    private fun readText(input: InputStream, size: Long, max: Int): String? {
        if (size <= 0 || size > max) return null
        val padded = ByteArray(((size + BLOCK - 1) / BLOCK * BLOCK).toInt())
        if (readBlock(input, padded) != padded.size) return null

        for (i in 0 until size.toInt() - 1) if (padded[i] == 0.toByte()) return null
        return text(padded, 0, size.toInt())
    }

    private fun skip(input: InputStream, bytes: Long): Boolean {
        val buffer = ByteArray(64 * 1024)
        var left = bytes
        while (left > 0) {
            val n = input.read(buffer, 0, minOf(left, buffer.size.toLong()).toInt())
            if (n < 0) return false
            left -= n
        }
        return true
    }

    private fun text(block: ByteArray, offset: Int, length: Int): String {
        var end = offset
        while (end < offset + length && block[end] != 0.toByte()) end++
        return String(block, offset, end - offset, Charsets.ISO_8859_1)
    }

    private fun octal(block: ByteArray, offset: Int, length: Int, allowLeadingSpace: Boolean = true): Long? {
        val field = text(block, offset, length)
        if (!allowLeadingSpace && field.startsWith(" ")) return null
        val digits = field.trim()
        if (digits.isEmpty()) return 0
        if (digits.any { it !in '0'..'7' }) return null
        return digits.toLongOrNull(8)
    }

    private fun checksumMatches(block: ByteArray): Boolean {
        val stored = octal(block, 148, 8) ?: return false
        var sum = 0L
        for (i in block.indices) sum += if (i in 148..155) 32 else block[i].toInt() and 0xff
        return sum == stored
    }

    private fun paxIsHarmless(records: String): Boolean =
        "path=" !in records && "size=" !in records && "GNU.sparse" !in records
}
