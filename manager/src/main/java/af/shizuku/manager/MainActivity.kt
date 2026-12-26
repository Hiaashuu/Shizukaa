package af.shizuku.manager

import af.shizuku.manager.home.ChangelogDialogFragment
import af.shizuku.manager.home.HomeActivity
import af.shizuku.manager.update.UpdateChecker
import af.shizuku.manager.utils.ShizukuStateMachine
import android.content.Intent
import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import io.sentry.Breadcrumb
import io.sentry.Sentry
import kotlinx.coroutines.launch
import timber.log.Timber

class MainActivity : HomeActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        try {
            Timber.d("Calling super.onCreate")
            Sentry.addBreadcrumb(Breadcrumb("Calling super.onCreate"))
            super.onCreate(savedInstanceState)

            if (af.shizuku.manager.utils.CrashHandler
                    .getLastCrashReport(this) != null
            ) {
                if (ShizukuSettings.isVectorEnabled() && BuildConfig.SENTRY_DSN.isEmpty()) {
                    showCrashReportDialog()
                }
            }

            markRestoreCheckedForExistingInstall()

            val currentCode =
                try {
                    packageManager.getPackageInfo(packageName, 0).versionCode
                } catch (_: Exception) {
                    BuildConfig.VERSION_CODE
                }
            val lastSeenOnboardingVersion = ShizukuSettings.getLastSeenOnboardingVersion()

            Timber.d("Checking onboarding status: lastSeen=$lastSeenOnboardingVersion, current=$currentCode")
            Sentry.addBreadcrumb(Breadcrumb("Checking onboarding status: lastSeen=$lastSeenOnboardingVersion, current=$currentCode"))

            val isExistingUser =
                ShizukuSettings.isOnboardingSeen() ||
                    ShizukuSettings.isReturningUser() ||
                    ShizukuSettings.getLastSeenChangelogVersion() != -1 ||
                    ShizukuSettings.getLastLaunchMode() != ShizukuSettings.LaunchMethod.UNKNOWN ||
                    ShizukuStateMachine.isRunning()
            if (!isExistingUser) {
                startActivity(Intent(this, af.shizuku.manager.onboarding.OnboardingActivity::class.java))
                finish()
                return
            }
            if (!ShizukuSettings.isOnboardingSeen()) ShizukuSettings.setOnboardingSeen()
            if (lastSeenOnboardingVersion < currentCode) ShizukuSettings.setLastSeenOnboardingVersion(currentCode)

            maybePromptChangelogStyle()

            Timber.d("MainActivity onCreate complete")
            Sentry.addBreadcrumb(Breadcrumb("MainActivity onCreate complete"))
        } catch (e: Exception) {
            Timber.e(e, "Crash in MainActivity.onCreate")
            Sentry.addBreadcrumb(Breadcrumb("MainActivity crash: ${e.message}"))
            Sentry.captureException(e)
            throw e
        }
    }

    override fun onStart() {
        try {
            super.onStart()

            ShizukuStateMachine.update()

            af.shizuku.manager.automation.AICoreAccessibilityHealer
                .reenableIfNeeded(this)
        } catch (e: Exception) {
            Timber.e(e, "Error in onStart")
            Sentry.captureException(e)
            throw e
        }
    }

    private fun markRestoreCheckedForExistingInstall() {
        if (ShizukuSettings.isOnboardingSeen() &&
            !af.shizuku.manager.utils.SettingsBackupManager
                .isRestoreChecked()
        ) {
            af.shizuku.manager.utils.SettingsBackupManager
                .markRestoreChecked()
            af.shizuku.manager.update.UpdateInstaller
                .deleteAllBackupCopies(this)
        }
    }

    private fun maybePromptChangelogStyle() {
        return
    }

    private fun checkAndShowChangelog(forceStylePicker: Boolean = false) {
        val currentCode =
            try {
                packageManager.getPackageInfo(packageName, 0).versionCode
            } catch (_: Exception) {
                0
            }
        val lastSeenCode = ShizukuSettings.getLastSeenChangelogVersion()
        if (currentCode <= lastSeenCode && !forceStylePicker) return

        val versionSuffix = BuildConfig.VERSION_NAME.removePrefix("Shizukaa ").trim()
        val tagName =
            when {

                Regex("""^\d+\.\d+\.\d+\.r\d+$""").matches(versionSuffix) -> versionSuffix

                versionSuffix.matches(Regex("""r\d+""")) -> versionSuffix

                Regex("""14\.\d+\.\d+\.r\d+""").containsMatchIn(versionSuffix) ->
                    "v${Regex("""\d+\.\d+\.\d+\.r\d+""").find(versionSuffix)!!.value}"
                else -> {
                    ShizukuSettings.setLastSeenChangelogVersion(currentCode)
                    return
                }
            }

        lifecycleScope.launch {
            val releases =
                try {
                    UpdateChecker.fetchReleasesSince(sinceVersionCode = lastSeenCode, maxReleases = 25)
                } catch (e: Exception) {
                    Timber.tag("MainActivity").w(e, "Failed to fetch releases")
                    emptyList()
                }

            if (isFinishing || isDestroyed) return@launch
            // The fetch can finish after onStop, when show() throws (SHIZUKUPLUS-9G). Leave the
            // version unseen so the changelog shows next time instead.
            if (supportFragmentManager.isStateSaved) return@launch

            if (releases.isNotEmpty()) {
                try {
                    ChangelogDialogFragment
                        .newInstance(releases, tagName, showStylePicker = forceStylePicker)
                        .show(supportFragmentManager, ChangelogDialogFragment.TAG)
                    ShizukuSettings.setLastSeenChangelogVersion(currentCode)
                } catch (e: Exception) {
                    Timber.w(e, "Failed to show changelog dialog")
                }
            } else if (forceStylePicker) {
                try {
                    ChangelogDialogFragment
                        .newInstance(emptyList(), tagName, showStylePicker = true)
                        .show(supportFragmentManager, ChangelogDialogFragment.TAG)
                } catch (e: Exception) {
                    Timber.w(e, "Failed to show changelog dialog")
                }
            }
        }
    }

    private fun showCrashReportDialog() {
        // Sentry already captured the original crash; this dialog lets users share a
        // human-readable report. It is optional — if the themed context is unavailable
        // (e.g. theme mismatch on old ROM) we silently clear the crash file and move on.
        try {
            MaterialAlertDialogBuilder(this)
                .setTitle(R.string.manual_report_title)
                .setMessage(R.string.crash_detected_dialog_message)
                .setPositiveButton(R.string.manual_report_button_github) { _, _ ->
                    lifecycleScope.launch {
                        af.shizuku.manager.utils.CrashReporter
                            .shareAsFile(this@MainActivity)
                        af.shizuku.manager.utils.CrashHandler
                            .clearLastCrash(this@MainActivity)
                    }
                }.setNegativeButton(R.string.crash_detected_dialog_ignore) { _, _ ->
                    af.shizuku.manager.utils.CrashHandler
                        .clearLastCrash(this)
                }.show()
        } catch (e: Exception) {
            Timber.e(e, "showCrashReportDialog failed — clearing crash file silently")
            Sentry.captureException(e)
            af.shizuku.manager.utils.CrashHandler
                .clearLastCrash(this)
        }
    }
}
