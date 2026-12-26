package af.shizuku.manager.utils

import af.shizuku.manager.R
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.Bitmap
import android.graphics.drawable.AdaptiveIconDrawable
import android.os.Build
import android.widget.ImageView
import androidx.collection.LruCache
import kotlinx.coroutines.*
import me.zhanghai.android.appiconloader.AppIconLoader
import rikka.core.util.BuildUtils
import timber.log.Timber
import java.lang.ref.WeakReference
import java.util.concurrent.Executor
import java.util.concurrent.Executors

object AppIconCache {
    private const val TAG = "AppIconCache"

    private class AppIconLruCache constructor(
        maxSize: Int,
    ) : LruCache<Triple<String, Int, Int>, Bitmap>(maxSize) {
        override fun sizeOf(
            key: Triple<String, Int, Int>,
            bitmap: Bitmap,
        ): Int = bitmap.byteCount / 1024
    }

    private val lruCache: LruCache<Triple<String, Int, Int>, Bitmap>
    private val labelCache = LruCache<String, String>(500)

    private val backgroundExecutor: Executor = Executors.newFixedThreadPool(1.coerceAtLeast(Runtime.getRuntime().availableProcessors() / 2))
    private val dispatcher: CoroutineDispatcher = backgroundExecutor.asCoroutineDispatcher()

    private val scope = CoroutineScope(SupervisorJob() + dispatcher)

    private val appIconLoaders = java.util.concurrent.ConcurrentHashMap<Int, AppIconLoader>()

    init {
        val maxMemory = Runtime.getRuntime().maxMemory() / 1024
        val availableCacheSize = (maxMemory / 4).toInt()
        lruCache = AppIconLruCache(availableCacheSize)
    }

    private fun get(
        packageName: String,
        userId: Int,
        size: Int,
    ): Bitmap? = lruCache[Triple(packageName, userId, size)]

    private fun put(
        packageName: String,
        userId: Int,
        size: Int,
        bitmap: Bitmap,
    ) {
        if (get(packageName, userId, size) == null) {
            lruCache.put(Triple(packageName, userId, size), bitmap)
        }
    }

    fun invalidate(packageName: String) {
        lruCache
            .snapshot()
            .keys
            .filter { it.first == packageName }
            .forEach { lruCache.remove(it) }
        labelCache.remove(packageName)
    }

    fun trimMemory(level: Int) {
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_COMPLETE ||
            level == android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            lruCache.evictAll()
            labelCache.evictAll()
        } else if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            lruCache.trimToSize(lruCache.size() / 2)
        }
    }

    fun getLabel(
        context: Context,
        info: ApplicationInfo,
    ): String {
        val cached = labelCache[info.packageName]
        if (cached != null) return cached
        val label = info.loadLabel(context.packageManager).toString()
        labelCache.put(info.packageName, label)
        return label
    }

    @SuppressLint("NewApi")
    fun getOrLoadBitmap(
        context: Context,
        info: ApplicationInfo,
        userId: Int,
        size: Int,
    ): Bitmap? {
        val cachedBitmap = get(info.packageName, userId, size)
        if (cachedBitmap != null) {
            return cachedBitmap
        }
        var loader = appIconLoaders[size]
        if (loader == null) {
            val appContext = context.applicationContext
            val shrinkNonAdaptiveIcons = BuildUtils.atLeast30 && appContext.applicationInfo.loadIcon(appContext.packageManager) is AdaptiveIconDrawable
            loader = AppIconLoader(size, shrinkNonAdaptiveIcons, appContext)
            appIconLoaders[size] = loader
        }
        val bitmap =
            try {
                loader.loadIcon(info, false)
            } catch (e: SecurityException) {

                Timber.tag(TAG).w("Skipping badged icon for ${info.packageName}: ${e.message}")
                null
            } catch (e: Throwable) {
                Timber.tag(TAG).e(e, "Failed to load icon for ${info.packageName}")
                null
            }
        if (bitmap != null) {
            put(info.packageName, userId, size, bitmap)
        }
        return bitmap
    }

    @JvmStatic
    fun loadIconBitmapAsync(
        context: Context,
        info: ApplicationInfo,
        userId: Int,
        view: ImageView,
    ): Job {
        val packageName = info.packageName

        val size =
            view.layoutParams?.width?.takeIf { it > 0 }
                ?: view.measuredWidth.takeIf { it > 0 }
                ?: context.resources.getDimensionPixelSize(R.dimen.default_app_icon_size)

        view.setTag(R.id.tag_app_icon_package, packageName)

        val weakView = WeakReference(view)
        return scope.launch {
            val cachedBitmap = get(packageName, userId, size)
            if (cachedBitmap != null) {
                withContext(Dispatchers.Main) {
                    val v = weakView.get() ?: return@withContext
                    if (v.getTag(R.id.tag_app_icon_package) == packageName) {
                        v.setImageBitmap(cachedBitmap)
                    }
                }
                return@launch
            }

            withContext(Dispatchers.Main) {
                val v = weakView.get() ?: return@withContext
                if (v.getTag(R.id.tag_app_icon_package) == packageName) {
                    if (Build.VERSION.SDK_INT >= 26) {
                        v.setImageResource(R.drawable.ic_default_app_icon)
                    } else {
                        v.setImageDrawable(null)
                    }
                }
            }

            val bitmap =
                try {
                    getOrLoadBitmap(context, info, userId, size)
                } catch (_: CancellationException) {
                    null
                } catch (e: SecurityException) {
                    Timber.tag(TAG).w("Skipping badged icon for $packageName: ${e.message}")
                    null
                } catch (e: Throwable) {
                    Timber.tag(TAG).e(e, "Failed to load icon for $packageName")
                    null
                }

            if (bitmap != null) {
                withContext(Dispatchers.Main) {
                    val v = weakView.get() ?: return@withContext
                    if (v.getTag(R.id.tag_app_icon_package) == packageName) {
                        v.setImageBitmap(bitmap)
                    }
                }
            }
        }
    }
}
