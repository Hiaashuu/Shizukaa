package af.shizuku.manager.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class NotifRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {

        val pending = goAsync()
        ShizukuReceiverStarter.restoreNotification(
            context,
            swipedNotice = intent.getBooleanExtra(ShizukuReceiverStarter.EXTRA_SWIPED_NOTICE, false),
            noticeStamp = intent.getLongExtra(ShizukuReceiverStarter.EXTRA_NOTICE_STAMP, 0L),
        ) { pending.finish() }
    }
}
