package af.shizuku.manager

import af.shizuku.manager.utils.SettingsBackupManager
import android.app.backup.BackupAgent
import android.app.backup.BackupDataInput
import android.app.backup.BackupDataOutput
import android.app.backup.FullBackupDataOutput
import android.os.ParcelFileDescriptor
import timber.log.Timber
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

class ShizukuBackupAgent : BackupAgent() {
    companion object {
        private const val TAG = "ShizukuBackupAgent"
        private const val SETTINGS_KEY = "shizukuplus_settings.json"
    }

    override fun onBackup(
        oldState: ParcelFileDescriptor?,
        data: BackupDataOutput,
        newState: ParcelFileDescriptor,
    ) {
        try {
            val bytes = SettingsBackupManager.withoutSecrets(SettingsBackupManager.export(this)).toByteArray(Charsets.UTF_8)
            data.writeEntityHeader(SETTINGS_KEY, bytes.size)
            data.writeEntityData(bytes, bytes.size)
            FileOutputStream(newState.fileDescriptor).use { fos ->
                DataOutputStream(fos).use { dos -> dos.writeLong(System.currentTimeMillis()) }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "onBackup failed")
        }
    }

    override fun onRestore(
        data: BackupDataInput,
        appVersionCode: Int,
        newState: ParcelFileDescriptor?,
    ) {
        try {
            while (data.readNextHeader()) {
                if (data.key == SETTINGS_KEY) {
                    val bytes = ByteArray(data.dataSize)
                    readFully(data, bytes)
                    val imported = SettingsBackupManager.importAndCommit(this, String(bytes, Charsets.UTF_8))
                    Timber.tag(TAG).d("onRestore key-value: imported=%s", imported)
                } else {
                    data.skipEntityData()
                }
            }
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "onRestore failed")
        }
    }

    override fun onFullBackup(data: FullBackupDataOutput) {

        val tmpFile = File(filesDir, SETTINGS_KEY)
        try {
            tmpFile.writeText(SettingsBackupManager.withoutSecrets(SettingsBackupManager.export(this)), Charsets.UTF_8)
            fullBackupFile(tmpFile, data)
            Timber.tag(TAG).d("onFullBackup: wrote %d bytes", tmpFile.length())
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "onFullBackup failed")
        } finally {
            tmpFile.delete()
        }
    }

    override fun onRestoreFile(
        data: ParcelFileDescriptor,
        size: Long,
        destination: File,
        type: Int,
        mode: Long,
        mtime: Long,
    ) {
        if (destination.name == SETTINGS_KEY) {

            try {
                val json =
                    FileInputStream(data.fileDescriptor).use { fis ->
                        DataInputStream(fis).use { dis ->
                            val bytes = ByteArray(size.toInt())
                            dis.readFully(bytes)
                            String(bytes, Charsets.UTF_8)
                        }
                    }
                val imported = SettingsBackupManager.importAndCommit(this, json)
                Timber.tag(TAG).d("onRestoreFile: imported=%s (%d bytes)", imported, size)
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "onRestoreFile failed")
            }
        }

    }

    private fun readFully(
        data: BackupDataInput,
        buf: ByteArray,
    ) {
        var offset = 0
        while (offset < buf.size) {
            val n = data.readEntityData(buf, offset, buf.size - offset)
            if (n <= 0) break
            offset += n
        }
    }
}
