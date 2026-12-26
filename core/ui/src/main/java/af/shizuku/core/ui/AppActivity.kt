package af.shizuku.core.ui

import android.animation.AnimatorListenerAdapter
import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.Resources.Theme
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.Window
import android.view.animation.LinearInterpolator
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatDelegate
import rikka.material.app.LocaleDelegate
import rikka.material.app.MaterialActivity

abstract class AppActivity : MaterialActivity() {

    companion object {

        @JvmStatic
        protected var suppressTransitionOnCreate = false

        @JvmStatic
        private var recreateSnapshot: Bitmap? = null
    }

    override fun attachBaseContext(newBase: Context) {
        val prefs = newBase.createDeviceProtectedStorageContext()
            .getSharedPreferences("settings", Context.MODE_PRIVATE)
        if (prefs.getBoolean("migrated_appcompat_locales", false)) {
            val appLocales = AppCompatDelegate.getApplicationLocales()
            LocaleDelegate.defaultLocale = if (!appLocales.isEmpty) {
                appLocales[0] ?: LocaleDelegate.systemLocale
            } else {

                LocaleDelegate.systemLocale
            }
        }
        super.attachBaseContext(newBase)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        if (!suppressTransitionOnCreate) {

            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                try {
                    window.requestFeature(Window.FEATURE_ACTIVITY_TRANSITIONS)
                    val axis =
                        if (materialScreenTransitions()) {
                            com.google.android.material.transition.platform.MaterialSharedAxis.X
                        } else {
                            com.google.android.material.transition.platform.MaterialSharedAxis.Z
                        }
                    window.enterTransition = com.google.android.material.transition.platform.MaterialSharedAxis(axis, true)
                    window.exitTransition = com.google.android.material.transition.platform.MaterialSharedAxis(axis, true)
                    window.reenterTransition = com.google.android.material.transition.platform.MaterialSharedAxis(axis, false)
                    window.returnTransition = com.google.android.material.transition.platform.MaterialSharedAxis(axis, false)
                } catch (_: Exception) {
                }
            }
        }

        if (suppressTransitionOnCreate) {
            window.enterTransition = null
            window.exitTransition = null
            window.reenterTransition = null
            window.returnTransition = null
            window.setWindowAnimations(0)
            @Suppress("DEPRECATION")
            overridePendingTransition(0, 0)
        }
        suppressTransitionOnCreate = false

        val prefs = createDeviceProtectedStorageContext().getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)

        val edgeToEdge = prefs.getBoolean("edge_to_edge_enabled", true)
                || Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM
        if (edgeToEdge) {
            enableEdgeToEdge()
        }
        if (prefs.getBoolean("blur_ui_enabled", false) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            window.setBackgroundBlurRadius(30)
        }
        super.onCreate(savedInstanceState)

        recreateSnapshot?.let { s ->
            if (!s.isRecycled) {
                window.setBackgroundDrawable(android.graphics.drawable.BitmapDrawable(resources, s))
            }
        }
    }

    override fun onPostCreate(savedInstanceState: Bundle?) {
        super.onPostCreate(savedInstanceState)

        val snapshot = recreateSnapshot ?: return
        recreateSnapshot = null

        val decorView = window.decorView
        val drawable = BitmapDrawable(resources, snapshot)
        try {

            drawable.setBounds(0, 0, snapshot.width, snapshot.height)
            decorView.overlay.add(drawable)

            ObjectAnimator.ofInt(drawable, "alpha", 255, 0).apply {
                duration = 220L
                interpolator = LinearInterpolator()
                addListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: android.animation.Animator) {
                        decorView.overlay.remove(drawable)
                        val ta = this@AppActivity.obtainStyledAttributes(
                            intArrayOf(android.R.attr.windowBackground)
                        )
                        window.setBackgroundDrawable(ta.getDrawable(0))
                        ta.recycle()
                        if (!snapshot.isRecycled) snapshot.recycle()
                    }
                })
                start()
            }
        } catch (_: Throwable) {
            decorView.overlay.remove(drawable)
            val ta = this.obtainStyledAttributes(intArrayOf(android.R.attr.windowBackground))
            window.setBackgroundDrawable(ta.getDrawable(0))
            ta.recycle()
            if (!snapshot.isRecycled) snapshot.recycle()
        }
    }

    override fun computeUserThemeKey(): String {
        return ThemeDelegateManager.getDelegate().getThemeKey(this)
    }

    override fun onApplyUserThemeResource(theme: Theme, isDecorView: Boolean) {
        ThemeDelegateManager.getDelegate().onApplyUserThemeResource(this, theme, isDecorView)
    }

    override fun onSupportNavigateUp(): Boolean {
        if (!super.onSupportNavigateUp()) {
            finishAfterTransition()
        }
        return true
    }

    protected fun materialScreenTransitions(): Boolean =
        runCatching {
            createDeviceProtectedStorageContext()
                .getSharedPreferences("settings", android.content.Context.MODE_PRIVATE)
                .getBoolean("experimental_screen_transitions", false)
        }.getOrDefault(false)

    fun recreateWithoutTransition() {
        window.setWindowAnimations(0)
        recreateSnapshot?.let { if (!it.isRecycled) it.recycle() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val view = window.decorView
            if (view.width > 0 && view.height > 0) {
                val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                try {

                    android.view.PixelCopy.request(window, bitmap, { result ->
                        val captured = if (result == android.view.PixelCopy.SUCCESS) bitmap else {
                            bitmap.recycle()
                            null
                        }
                        if (!isFinishing) {
                            recreateSnapshot = captured

                            suppressTransitionOnCreate = true
                            recreate()
                        } else {
                            captured?.recycle()
                        }
                    }, Handler(Looper.getMainLooper()))
                    return
                } catch (_: Exception) {
                    bitmap.recycle()

                }
            }

        } else {
            recreateSnapshot = captureWindowSnapshot()
        }
        suppressTransitionOnCreate = true
        recreate()
    }

    private fun captureWindowSnapshot(): Bitmap? {
        return try {
            val view: View = window.decorView
            if (view.width <= 0 || view.height <= 0) return null
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            bitmap
        } catch (_: Throwable) {
            null
        }
    }
}
