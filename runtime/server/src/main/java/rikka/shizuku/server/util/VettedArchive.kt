package rikka.shizuku.server.util

import android.os.ParcelFileDescriptor
import android.util.Log
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.util.UUID
import java.util.zip.GZIPInputStream

object VettedArchive {

    const val MAX_STAGED_BYTES = 8L shl 30

    const val MAX_EXPANDED_BYTES = 32L shl 30

    val STAGING_DIR = File("/data/local/tmp")

    fun extract(source: ParcelFileDescriptor, destDir: String, runAs: String?, tag: String): Boolean =
        extract(ParcelFileDescriptor.AutoCloseInputStream(source), destDir, runAs, tag)

    fun extract(
        source: InputStream,
        destDir: String,
        runAs: String?,
        tag: String,
        stagingDir: File = STAGING_DIR,
        maxStagedBytes: Long = MAX_STAGED_BYTES,
        maxExpandedBytes: Long = MAX_EXPANDED_BYTES,
    ): Boolean {
        var staged: FileChannel? = null
        return try {
            source.use { input ->
                staged = openUnlinked(File(stagingDir, "splus-restore-${UUID.randomUUID()}.archive"))
                if (!copyCapped(input, staged!!, maxStagedBytes)) {
                    Log.e(tag, "restore refused: archive is larger than $maxStagedBytes bytes")
                    return false
                }
            }
            val channel = staged!!
            val gzip = isGzip(channel)
            channel.position(0)
            val raw = Channels.newInputStream(channel).buffered()
            val entries = TarReader.read(if (gzip) GZIPInputStream(raw) else raw, maxExpandedBytes)
            if (entries == null || !ArchiveVetting.isSafe(entries)) {
                Log.e(tag, "restore refused: archive is malformed, too large, or writes through a link or outside the folder")
                return false
            }
            if (runAs == null) File(destDir).mkdirs()
            val command = buildList {
                if (runAs != null) { add("run-as"); add(runAs) }
                add("tar"); add(if (gzip) "-xzf" else "-xf"); add("-"); add("-C"); add(destDir)
            }
            runTar(command, channel, tag)
        } catch (e: Exception) {
            Log.e(tag, "restore failed", e)
            false
        } finally {
            runCatching { staged?.close() }
        }
    }

    private fun openUnlinked(file: File): FileChannel {
        val channel = try {
            FileChannel.open(
                file.toPath(),
                java.nio.file.StandardOpenOption.CREATE_NEW,
                java.nio.file.StandardOpenOption.READ,
                java.nio.file.StandardOpenOption.WRITE,
            )
        } catch (_: LinkageError) {

            if (!file.createNewFile()) throw IOException("staging file already exists")
            RandomAccessFile(file, "rw").channel
        }
        file.delete()
        return channel
    }

    private fun copyCapped(input: InputStream, channel: FileChannel, maxBytes: Long): Boolean {
        val out = Channels.newOutputStream(channel)
        val buffer = ByteArray(64 * 1024)
        var total = 0L
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            total += n
            if (total > maxBytes) return false
            out.write(buffer, 0, n)
        }
        return true
    }

    private fun isGzip(channel: FileChannel): Boolean {
        val magic = java.nio.ByteBuffer.allocate(2)
        channel.read(magic, 0)
        return magic.position() == 2 && magic[0] == 0x1f.toByte() && magic[1] == 0x8b.toByte()
    }

    private fun runTar(command: List<String>, archive: FileChannel, tag: String): Boolean {
        val proc = ProcessBuilder(command).redirectErrorStream(true).start()
        try {
            archive.position(0)
            val feeder = Thread {
                try {
                    proc.outputStream.use { Channels.newInputStream(archive).copyTo(it) }
                } catch (_: Exception) {

                    runCatching { proc.outputStream.close() }
                }
            }.also { it.isDaemon = true; it.start() }
            val output = proc.inputStream.bufferedReader().readText()
            val exitCode = proc.waitFor()
            feeder.join()
            if (exitCode != 0) Log.e(tag, "restore: tar exited with $exitCode: ${output.take(2000)}")
            return exitCode == 0
        } finally {
            proc.destroy()
        }
    }
}
