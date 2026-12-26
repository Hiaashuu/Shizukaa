package af.shizuku.manager.automation.locale

import af.shizuku.manager.automation.locale.LocalePluginContract.RESULT_CONDITION_SATISFIED
import af.shizuku.manager.automation.locale.LocalePluginContract.RESULT_CONDITION_UNSATISFIED
import af.shizuku.manager.utils.ShizukuStateMachine
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class LocaleConditionQueryReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        resultCode =
            if (ShizukuStateMachine.isRunning()) {
                RESULT_CONDITION_SATISFIED
            } else {
                RESULT_CONDITION_UNSATISFIED
            }
    }
}
