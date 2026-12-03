package az.orimind.ubuntuterminal

import android.system.Os
import java.io.File
import java.io.FileInputStream
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.GZIPInputStream

/** Safe, dependency-free tar.gz extractor for Ubuntu Base archives. */
internal object TarExtractor {
    data class Result(val files: Int, val skipped: Int)

    fun extract(
        archive: File,
        destination: File,
        onProgress: (done: Long, total: Long) -> Unit = { _, _ -> }
    ): Result {
        destination.mkdirs()
        val destinationCanonical = destination.canonicalFile
        val total = archive.length()
        val counting = CountingStream(FileInputStream(archive).buffered(64 * 1024))
        val directoryModes = arrayListOf<Pair<File, Int>>()
        var files = 0
        var skipped = 0
        var lastReport = 0L

        GZIPInputStream(counting, 64 * 1024).use { input ->
            val header = ByteArray(512)
            var longName: String? = null
            var longLink: String? = null
            var paxPath: String? = null
            var paxLink: String? = null

            while (true) {
                if (!readFully(input, header)) break
                if (header.all { it == 0.toByte() }) break

                var name = cString(header, 0, 100)
                val mode = octal(header, 100, 8).toInt()
                val size = octal(header, 124, 12)
                val type = header[156].toInt().toChar()
                var link = cString(header, 157, 100)
                if (cString(header, 257, 5) == "ustar") {
                    val prefix = cString(header, 345, 155)
                    if (prefix.isNotEmpty()) name = "$prefix/$name"
                }

                when (type) {
                    'L' -> { longName = readString(input, size); continue }
                    'K' -> { longLink = readString(input, size); continue }
                    'x' -> {
                        parsePax(readString(input, size)).forEach { (key, value) ->
                            if (key == "path") paxPath = value
                            if (key == "linkpath") paxLink = value
                        }
                        continue
                    }
                    'g' -> { skip(input, size + padding(size)); continue }
                }

                (paxPath ?: longName)?.let { name = it }
                (paxLink ?: longLink)?.let { link = it }
                longName = null; longLink = null; paxPath = null; paxLink = null

                val relative = name.removePrefix("./").trimStart('/').trimEnd('/')
                if (relative.isEmpty() || relative.split('/').any { it == ".." }) {
                    skip(input, size + padding(size)); skipped++; continue
                }
                val target = File(destination, relative)
                val parent = target.parentFile
                parent?.mkdirs()
                if (parent != null && !parent.canonicalFile.path.startsWith(destinationCanonical.path)) {
                    skip(input, size + padding(size)); skipped++; continue
                }

                when (type) {
                    '5' -> {
                        target.mkdirs()
                        directoryModes += target to mode
                    }
                    '2' -> {
                        target.delete()
                        Os.symlink(link, target.path)
                        files++
                    }
                    '1' -> {
                        val source = File(destination, link.trimStart('/').removePrefix("./"))
                        target.delete()
                        if (source.exists()) source.copyTo(target, overwrite = true)
                        Os.chmod(target.path, (mode and 0x1FF) or 0x180)
                        files++
                    }
                    '0', '\u0000', '7' -> {
                        target.delete()
                        target.outputStream().buffered(64 * 1024).use { output ->
                            var remaining = size
                            val buffer = ByteArray(64 * 1024)
                            while (remaining > 0) {
                                val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
                                if (count < 0) error("tar: $relative faylında arxiv yarımçıqdır")
                                output.write(buffer, 0, count)
                                remaining -= count
                            }
                        }
                        skip(input, padding(size))
                        Os.chmod(target.path, (mode and 0x1FF) or 0x180)
                        files++
                    }
                    else -> { skip(input, size + padding(size)); skipped++ }
                }

                if (counting.count - lastReport > 256 * 1024) {
                    lastReport = counting.count
                    onProgress(counting.count, total)
                }
            }
        }

        directoryModes.asReversed().forEach { (directory, mode) ->
            runCatching { Os.chmod(directory.path, (mode and 0x1FF) or 0x1C0) }
        }
        onProgress(total, total)
        return Result(files, skipped)
    }

    private fun padding(size: Long) = (512 - size % 512) % 512

    private fun skip(input: InputStream, bytes: Long) {
        var remaining = bytes
        val buffer = ByteArray(16 * 1024)
        while (remaining > 0) {
            val count = input.read(buffer, 0, minOf(buffer.size.toLong(), remaining).toInt())
            if (count < 0) return
            remaining -= count
        }
    }

    private fun readString(input: InputStream, size: Long): String {
        check(size <= Int.MAX_VALUE) { "tar: metadata çox böyükdür" }
        val bytes = ByteArray(size.toInt())
        if (!readFully(input, bytes)) error("tar: metadata yarımçıqdır")
        skip(input, padding(size))
        return String(bytes, Charsets.UTF_8).trimEnd('\u0000', '\n')
    }

    private fun parsePax(text: String): List<Pair<String, String>> = text.split('\n').mapNotNull { record ->
        val space = record.indexOf(' ')
        if (space < 0) return@mapNotNull null
        val keyValue = record.substring(space + 1)
        val equals = keyValue.indexOf('=')
        if (equals < 0) null else keyValue.substring(0, equals) to keyValue.substring(equals + 1)
    }

    private fun readFully(input: InputStream, bytes: ByteArray): Boolean {
        var offset = 0
        while (offset < bytes.size) {
            val count = input.read(bytes, offset, bytes.size - offset)
            if (count < 0) {
                if (offset == 0) return false
                error("tar: başlıq yarımçıqdır")
            }
            offset += count
        }
        return true
    }

    private fun cString(bytes: ByteArray, offset: Int, length: Int): String {
        var end = offset
        while (end < offset + length && bytes[end] != 0.toByte()) end++
        return String(bytes, offset, end - offset, Charsets.UTF_8)
    }

    private fun octal(bytes: ByteArray, offset: Int, length: Int): Long {
        if (bytes[offset].toInt() and 0x80 != 0) {
            var value = (bytes[offset].toInt() and 0x7F).toLong()
            for (index in 1 until length) {
                value = (value shl 8) or (bytes[offset + index].toLong() and 0xFF)
            }
            return value
        }
        var value = 0L
        var started = false
        for (index in offset until offset + length) {
            val character = bytes[index].toInt().toChar()
            if (character in '0'..'7') {
                value = value * 8 + (character - '0')
                started = true
            } else if (started || (character != ' ' && character != '\u0000')) break
        }
        return value
    }

    private class CountingStream(input: InputStream) : FilterInputStream(input) {
        var count = 0L
        override fun read(): Int = super.read().also { if (it >= 0) count++ }
        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            super.read(buffer, offset, length).also { if (it > 0) count += it }
    }
}
