package af.shizuku.manager.database

import android.content.Context
import android.os.Build
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import timber.log.Timber

internal fun <T : RoomDatabase> buildRoomDatabaseWithStorageFallback(
    context: Context,
    databaseName: String,
    klass: Class<T>,
    logTag: String,
    vararg migrations: Migration,
): T {
    val candidates = buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            add(context.createDeviceProtectedStorageContext())
        }
        add(context.applicationContext)
    }

    for (ctx in candidates) {
        val dbFile = ctx.getDatabasePath(databaseName)
        val parent = dbFile.parentFile
        if (parent != null && !parent.exists()) {
            parent.mkdirs()
        }
        if (parent == null || parent.exists()) {
            return Room.databaseBuilder(ctx, klass, databaseName)
                .fallbackToDestructiveMigration()
                .apply { if (migrations.isNotEmpty()) addMigrations(*migrations) }
                .build()
        }
        Timber.tag(logTag).w("mkdirs failed for ${parent.absolutePath}, trying next context")
    }

    Timber.tag(logTag).e("All storage contexts failed; falling back to in-memory database")
    return Room.inMemoryDatabaseBuilder(context.applicationContext, klass)
        .fallbackToDestructiveMigration()
        .build()
}
