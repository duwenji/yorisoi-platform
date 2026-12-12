package io.github.duwenji.yorisoi.core.format

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipException
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

/** Why a ZIP can't be read as a channel package (API-CHANNEL-PACKAGE 確認の手順 2, `bad_archive`). */
class ArchiveException(message: String) : Exception(message)

/**
 * Unpacks a third-party channel package (API-CHANNEL-PACKAGE 確認の手順 2): a ZIP, stored or deflated, whose
 * entries are plain relative paths. Sizes are counted while reading, so an archive that inflates
 * beyond the limit is cut off rather than unpacked.
 *
 * [open] unpacks into memory, for a channel's package (2MB). [openFile] reads a collection's package
 * (up to 20MB) from where it lies on the device, one file at a time (REQ-LARGE-COLLECTIONS D-7).
 */
object PackageArchive {
    fun open(zip: ByteArray, maxBytes: Int = StationValidator.MAX_TOTAL_BYTES): StationFiles {
        val files = LinkedHashMap<String, ByteArray>()
        var total = 0L
        try {
            ZipInputStream(ByteArrayInputStream(zip)).use { input ->
                while (true) {
                    val entry = input.nextEntry ?: break
                    val name = entry.name
                    checkPath(name)
                    if (entry.isDirectory) continue
                    if (name in files) throw ArchiveException("$name appears twice")
                    if (files.size >= StationValidator.MAX_FILES) throw ArchiveException("more than ${StationValidator.MAX_FILES} files")
                    val out = ByteArrayOutputStream()
                    val buffer = ByteArray(8192)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        total += n
                        if (total > maxBytes) {
                            throw ArchiveException("more than $maxBytes bytes unpacked")
                        }
                        out.write(buffer, 0, n)
                    }
                    files[name] = out.toByteArray()
                }
            }
        } catch (e: IOException) {
            // Not a ZIP, a broken one, or a compression method other than stored or deflated.
            throw ArchiveException("not a readable ZIP: ${e.message}")
        } catch (e: IllegalArgumentException) {
            // ZipInputStream's answer to entry names that aren't valid UTF-8.
            throw ArchiveException("not a readable ZIP: ${e.message}")
        }
        if (files.isEmpty()) throw ArchiveException("empty archive")
        return MemoryStationFiles(files)
    }

    /**
     * Opens a package kept as a file, reading only its directory now; each file is inflated when read.
     * The same checks as [open]: paths, duplicates, [StationValidator.MAX_FILES], and [maxBytes] in all.
     * Each file is cut off at the size the directory gives, so the total holds while reading too.
     * Close it when done with it.
     */
    fun openFile(file: File, maxBytes: Long): ZipStationFiles {
        val zip = try {
            ZipFile(file)
        } catch (e: IOException) {
            throw ArchiveException("not a readable ZIP: ${e.message}")
        }
        try {
            val sizes = LinkedHashMap<String, Long>()
            var total = 0L
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                val entry = entries.nextElement()
                val name = entry.name
                checkPath(name)
                if (entry.isDirectory) continue
                if (name in sizes) throw ArchiveException("$name appears twice")
                if (sizes.size >= StationValidator.MAX_FILES) throw ArchiveException("more than ${StationValidator.MAX_FILES} files")
                val size = entry.size
                if (size < 0) throw ArchiveException("$name has no size")
                total += size
                if (total > maxBytes) throw ArchiveException("more than $maxBytes bytes unpacked")
                sizes[name] = size
            }
            if (sizes.isEmpty()) throw ArchiveException("empty archive")
            return ZipStationFiles(zip, sizes)
        } catch (e: Exception) {
            zip.close()
            when (e) {
                is ArchiveException -> throw e
                is IllegalArgumentException -> throw ArchiveException("not a readable ZIP: ${e.message}")
                else -> throw e
            }
        }
    }

    /** Only plain relative paths: no absolute paths, `..`, backslashes, drive letters or empty segments. */
    private fun checkPath(name: String) {
        val path = name.removeSuffix("/")
        val bad = path.isEmpty() || path.startsWith("/") || '\\' in path || ':' in path ||
            path.split('/').any { it.isEmpty() || it == "." || it == ".." }
        if (bad) throw ArchiveException("bad path \"$name\"")
    }
}

/**
 * A package's files read from its ZIP on the device ([PackageArchive.openFile]). A file that inflates
 * past the size its directory gives, or can't be inflated, is an [ArchiveException].
 */
class ZipStationFiles internal constructor(private val zip: ZipFile, private val sizes: Map<String, Long>) : StationFiles, Closeable {
    override fun list(): List<String> = sizes.keys.toList()

    override fun size(path: String): Long? = sizes[path]

    override fun read(path: String): ByteArray? {
        val size = sizes[path] ?: return null
        return try {
            zip.getInputStream(zip.getEntry(path)).use { readExactly(it, size, path) }
        } catch (e: ZipException) {
            throw ArchiveException("$path: ${e.message}")
        } catch (e: IOException) {
            throw ArchiveException("$path: ${e.message}")
        }
    }

    override fun close() = zip.close()

    private fun readExactly(input: InputStream, size: Long, path: String): ByteArray {
        val out = ByteArray(size.toInt())
        var at = 0
        while (at < out.size) {
            val n = input.read(out, at, out.size - at)
            if (n < 0) throw ArchiveException("$path is shorter than $size bytes")
            at += n
        }
        if (input.read() >= 0) throw ArchiveException("$path is longer than $size bytes")
        return out
    }
}

/** Files held in memory, e.g. unpacked from a package. */
class MemoryStationFiles(private val files: Map<String, ByteArray>) : StationFiles {
    override fun list(): List<String> = files.keys.toList()

    override fun read(path: String): ByteArray? = files[path]
}
