package af.shizuku.manager.security

import af.shizuku.manager.R
import android.content.Context
import android.os.Build
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

class BiometricLock(
    private val activity: FragmentActivity,
) {
    private val allowedAuthenticators =
        BiometricManager.Authenticators.BIOMETRIC_STRONG or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun authenticate(
        onSuccess: (BiometricPrompt.CryptoObject?) -> Unit,
        onError: (Int) -> Unit,
        crypto: BiometricPrompt.CryptoObject? = null,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val biometricPrompt =
            BiometricPrompt(
                activity,
                executor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        onSuccess(result.cryptoObject)
                    }

                    override fun onAuthenticationError(
                        errorCode: Int,
                        errString: CharSequence,
                    ) {
                        onError(errorCode)
                    }
                },
            )

        val promptInfoBuilder =
            BiometricPrompt.PromptInfo
                .Builder()
                .setTitle(activity.getString(R.string.biometric_prompt_title))
                .setSubtitle(activity.getString(R.string.biometric_prompt_subtitle))

        if (crypto != null && Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {

            promptInfoBuilder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_STRONG)
            promptInfoBuilder.setNegativeButtonText(activity.getString(android.R.string.cancel))
        } else {
            promptInfoBuilder.setAllowedAuthenticators(allowedAuthenticators)
        }
        val promptInfo = promptInfoBuilder.build()

        if (crypto != null) {
            biometricPrompt.authenticate(promptInfo, crypto)
        } else {
            biometricPrompt.authenticate(promptInfo)
        }
    }

    fun canAuthenticate(context: Context): Boolean {
        val biometricManager = BiometricManager.from(context)
        return biometricManager.canAuthenticate(allowedAuthenticators) == BiometricManager.BIOMETRIC_SUCCESS
    }
}
