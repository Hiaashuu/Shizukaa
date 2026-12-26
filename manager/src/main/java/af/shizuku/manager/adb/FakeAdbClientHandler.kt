package af.shizuku.manager.adb

import android.content.Context
import android.content.SharedPreferences
import rikka.shizuku.Shizuku
import rikka.shizuku.ShizukuRemoteProcess
import timber.log.Timber
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class FakeAdbClientHandler(
    private val context: Context,
    private val socket: Socket,
) {
    companion object {
        private const val TAG = "FakeAdbClient"
        private const val PREFS_NAME = "fake_adb_keys"
        private const val MAX_ADB_PAYLOAD_SIZE = 16 * 1024 * 1024

        private const val AUTH_READ_TIMEOUT_MS = 30_000
        private const val MAX_SIGNATURE_ATTEMPTS = 10

        private val localIdCounter = AtomicInteger(1)
    }

    private val inputStream = DataInputStream(socket.getInputStream())
    private val outputStream = DataOutputStream(socket.getOutputStream())

    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val activeProcesses = ConcurrentHashMap<Int, ShizukuRemoteProcess>()

    fun loop() {
        socket.soTimeout = AUTH_READ_TIMEOUT_MS

        var msg = readMessage()
        if (msg.command != AdbProtocol.A_CNXN) {
            Timber.tag(TAG).w("Expected CNXN, got ${msg.command}")
            return
        }

        val token = ByteArray(20)
        java.security.SecureRandom().nextBytes(token)
        writeMessage(AdbMessage(AdbProtocol.A_AUTH, AdbProtocol.ADB_AUTH_TOKEN, 0, token))

        var authenticated = false
        var signatureAttempts = 0
        while (!authenticated) {
            msg = readMessage()
            if (msg.command == AdbProtocol.A_AUTH) {
                if (msg.arg0 == AdbProtocol.ADB_AUTH_SIGNATURE) {
                    val signature =
                        msg.data ?: run {
                            Timber.tag(TAG).w("AUTH_SIGNATURE with null data — ignoring")
                            continue
                        }
                    if (++signatureAttempts > MAX_SIGNATURE_ATTEMPTS) {
                        Timber.tag(TAG).w("Too many signature attempts; closing")
                        return
                    }
                    if (verifySignature(token, signature)) {
                        authenticated = true
                        writeMessage(AdbMessage(AdbProtocol.A_CNXN, AdbProtocol.A_VERSION, AdbProtocol.A_MAXDATA, "device::"))
                    } else {

                        java.security.SecureRandom().nextBytes(token)
                        writeMessage(AdbMessage(AdbProtocol.A_AUTH, AdbProtocol.ADB_AUTH_TOKEN, 0, token))
                    }
                } else if (msg.arg0 == AdbProtocol.ADB_AUTH_RSAPUBLICKEY) {
                    val rawKeyData =
                        msg.data ?: run {
                            Timber.tag(TAG).w("AUTH_RSAPUBLICKEY with null data — ignoring")
                            continue
                        }
                    val pubKeyStr = String(rawKeyData).trimEnd('\u0000')

                    val allowed = promptUserForPairingBlocking(pubKeyStr)
                    if (allowed) {
                        authorizeKey(pubKeyStr)
                        authenticated = true
                        writeMessage(AdbMessage(AdbProtocol.A_CNXN, AdbProtocol.A_VERSION, AdbProtocol.A_MAXDATA, "device::"))
                    } else {
                        Timber.tag(TAG).w("User denied pairing for key ${FakeAdbPairingActivity.fingerprint(pubKeyStr)}")
                        return
                    }
                }
            } else {
                Timber.tag(TAG).e("Expected AUTH, got ${msg.command}")
                return
            }
        }

        Timber.tag(TAG).i("Client authenticated. Entering multiplex loop.")

        socket.soTimeout = 0

        while (true) {
            msg = readMessage()
            when (msg.command) {
                AdbProtocol.A_OPEN -> {
                    val remoteId = msg.arg0
                    val rawData = msg.data
                    if (rawData == null) {
                        Timber.tag(TAG).w("A_OPEN with null data — closing channel")
                        writeMessage(AdbMessage(AdbProtocol.A_CLSE, 0, remoteId, ByteArray(0)))
                    } else {
                        val destination = String(rawData).trimEnd('\u0000')
                        if (destination.startsWith("shell:")) {
                            val cmd = destination.substring(6)
                            startShellProcess(remoteId, cmd)
                        } else {
                            Timber.tag(TAG).w("Unsupported destination: $destination")
                            writeMessage(AdbMessage(AdbProtocol.A_CLSE, 0, remoteId, ByteArray(0)))
                        }
                    }
                }
                AdbProtocol.A_WRTE -> {
                    val localId = msg.arg0
                    val remoteId = msg.arg1
                    val writeData = msg.data
                    val process = activeProcesses[localId]
                    if (process != null && writeData != null) {
                        try {
                            process.outputStream.write(writeData)
                            process.outputStream.flush()
                            writeMessage(AdbMessage(AdbProtocol.A_OKAY, localId, remoteId, ByteArray(0)))
                        } catch (e: Exception) {
                            Timber.tag(TAG).e(e, "Error writing to process stdin")
                        }
                    }
                }
                AdbProtocol.A_CLSE -> {
                    val localId = msg.arg0
                    val process = activeProcesses.remove(localId)
                    process?.destroy()
                }
            }
        }
    }

    private fun startShellProcess(
        remoteId: Int,
        cmd: String,
    ) {
        val localId = localIdCounter.getAndIncrement()
        try {

            writeMessage(AdbMessage(AdbProtocol.A_OKAY, localId, remoteId, ByteArray(0)))

            val commandArray = if (cmd.isEmpty()) arrayOf("sh") else arrayOf("sh", "-c", cmd)

            val process =
                Shizuku.newProcess(commandArray, null, null)
                    ?: throw IllegalStateException("Shizuku.newProcess returned null")
            activeProcesses[localId] = process

            Thread {
                val buf = ByteArray(AdbProtocol.A_MAXDATA)
                try {
                    while (true) {
                        val r = process.inputStream.read(buf)
                        if (r <= 0) break
                        writeMessage(AdbMessage(AdbProtocol.A_WRTE, localId, remoteId, buf.copyOf(r)))

                    }
                } catch (_: Exception) {
                }

                try {
                    while (true) {
                        val r = process.errorStream.read(buf)
                        if (r <= 0) break
                        writeMessage(AdbMessage(AdbProtocol.A_WRTE, localId, remoteId, buf.copyOf(r)))
                    }
                } catch (_: Exception) {
                }

                process.waitFor()
                process.destroy()
                activeProcesses.remove(localId)
                writeMessage(AdbMessage(AdbProtocol.A_CLSE, localId, remoteId, ByteArray(0)))
            }.also { it.isDaemon = true }.start()
        } catch (e: Exception) {
            Timber.tag(TAG).e(e, "Failed to start shell process")
            writeMessage(AdbMessage(AdbProtocol.A_CLSE, localId, remoteId, ByteArray(0)))
        }
    }

    private fun verifySignature(
        token: ByteArray,
        signature: ByteArray,
    ): Boolean {
        val allKeys = prefs.getStringSet("keys", emptySet()) ?: emptySet()
        for (keyStr in allKeys) {
            try {
                if (verifyAdbTokenSignature(parseAdbPublicKey(keyStr), token, signature)) return true
            } catch (e: Exception) {
                Timber.tag(TAG).e(e, "Error verifying signature")
            }
        }
        return false
    }

    private fun authorizeKey(pubKeyStr: String) {
        val allKeys = prefs.getStringSet("keys", emptySet())?.toMutableSet() ?: mutableSetOf()
        allKeys.add(pubKeyStr)
        prefs.edit().putStringSet("keys", allKeys).apply()
    }

    private fun promptUserForPairingBlocking(pubKeyStr: String): Boolean {
        Timber.tag(TAG).i("Prompting user for pairing...")

        return FakeAdbPairingActivity.requestPairingSync(context, pubKeyStr)
    }

    private fun readMessage(): AdbMessage {
        val header = ByteArray(24)
        inputStream.readFully(header)
        val buf =
            java.nio.ByteBuffer
                .wrap(header)
                .order(java.nio.ByteOrder.LITTLE_ENDIAN)
        val command = buf.int
        val arg0 = buf.int
        val arg1 = buf.int
        val data_length = buf.int
        val data_crc32 = buf.int
        val magic = buf.int

        if (magic != command.inv() ||
            command !in
            intArrayOf(
                AdbProtocol.A_SYNC,
                AdbProtocol.A_CNXN,
                AdbProtocol.A_AUTH,
                AdbProtocol.A_OPEN,
                AdbProtocol.A_OKAY,
                AdbProtocol.A_CLSE,
                AdbProtocol.A_WRTE,
                AdbProtocol.A_STLS,
            )
        ) {
            throw NonAdbPeerException()
        }

        var data: ByteArray? = null
        if (data_length > 0) {

            if (data_length > MAX_ADB_PAYLOAD_SIZE) {
                throw java.io.IOException("ADB message data_length $data_length exceeds max $MAX_ADB_PAYLOAD_SIZE")
            }
            data = ByteArray(data_length)
            inputStream.readFully(data)
        }
        return AdbMessage(command, arg0, arg1, data_length, data_crc32, magic, data)
    }

    private fun writeMessage(msg: AdbMessage) {
        synchronized(outputStream) {
            outputStream.write(msg.toByteArray())
            outputStream.flush()
        }
    }
}

internal class NonAdbPeerException : java.io.IOException("Peer is not an adb client")

private val SHA1_DIGEST_INFO_PREFIX =
    byteArrayOf(0x30, 0x21, 0x30, 0x09, 0x06, 0x05, 0x2b, 0x0e, 0x03, 0x02, 0x1a, 0x05, 0x00, 0x04, 0x14)

internal fun verifyAdbTokenSignature(
    publicKey: java.security.PublicKey,
    token: ByteArray,
    signature: ByteArray,
): Boolean =
    runCatching {
        java.security.Signature.getInstance("NONEwithRSA").run {
            initVerify(publicKey)
            update(SHA1_DIGEST_INFO_PREFIX)
            update(token)
            verify(signature)
        }
    }.getOrDefault(false)
