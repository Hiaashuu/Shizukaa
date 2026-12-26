-keep class af.shizuku.manager.database.ActivityLogRoom { *; }

-keep class af.shizuku.manager.database.ActivityLogDao { *; }

-keep class af.shizuku.manager.database.ActivityLogDatabase { *; }

-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**
