package af.shizuku.manager.adb

import af.shizuku.manager.R
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Base64
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.security.MessageDigest
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock

class FakeAdbPairingActivity : Activity() {
    companion object {
        private const val EXTRA_REQUEST_ID = "request_id"
        private const val EXTRA_FINGERPRINT = "fingerprint"
        private const val PROMPT_TIMEOUT_SECONDS = 60L

        private class Request {
            val latch = CountDownLatch(1)

            @Volatile var allowed = false
        }

        private val pending = ConcurrentHashMap<String, Request>()

        private val promptLock = ReentrantLock()

        fun requestPairingSync(
            context: Context,
            pubKeyStr: String,
        ): Boolean {
            if (!promptLock.tryLock()) return false
            val id = UUID.randomUUID().toString()
            val request = Request()
            pending[id] = request
            try {
                context.startActivity(
                    Intent(context, FakeAdbPairingActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK
                        putExtra(EXTRA_REQUEST_ID, id)
                        putExtra(EXTRA_FINGERPRINT, fingerprint(pubKeyStr))
                    },
                )
                return request.latch.await(PROMPT_TIMEOUT_SECONDS, TimeUnit.SECONDS) && request.allowed
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
                return false
            } finally {
                pending.remove(id)
                promptLock.unlock()
            }
        }

        fun fingerprint(pubKeyStr: String): String {
            val keyBytes =
                runCatching { Base64.decode(pubKeyStr.substringBefore(' '), Base64.DEFAULT) }
                    .getOrDefault(pubKeyStr.toByteArray())
            return MessageDigest
                .getInstance("MD5")
                .digest(keyBytes)
                .joinToString(":") { "%02X".format(it) }
        }

        private fun answer(
            id: String?,
            allowed: Boolean,
        ) {
            val request = id?.let { pending[it] } ?: return

            if (request.latch.count == 0L) return
            request.allowed = allowed
            request.latch.countDown()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val id = intent.getStringExtra(EXTRA_REQUEST_ID)

        if (id == null || !pending.containsKey(id)) {
            finish()
            return
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.fake_adb_pairing_title)
            .setMessage(getString(R.string.fake_adb_pairing_message, intent.getStringExtra(EXTRA_FINGERPRINT).orEmpty()))
            .setPositiveButton(R.string.fake_adb_pairing_allow) { _, _ ->
                answer(id, true)
                finish()
            }.setNegativeButton(R.string.fake_adb_pairing_deny) { _, _ ->
                answer(id, false)
                finish()
            }.setOnCancelListener {
                answer(id, false)
                finish()
            }.setCancelable(false)
            .show()
    }

    override fun onDestroy() {

        if (isFinishing) answer(intent.getStringExtra(EXTRA_REQUEST_ID), false)
        super.onDestroy()
    }
}
