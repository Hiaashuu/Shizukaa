-keep class af.shizuku.manager.database.ActivityLogRoom { *; }

-keep class af.shizuku.manager.database.ActivityLogDao { *; }

-keep class af.shizuku.manager.database.ActivityLogDatabase { *; }

-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *

-keepattributes InnerClasses,EnclosingMethod
-keep,includedescriptorclasses class af.shizuku.manager.database.**$$serializer { *; }
-keepclassmembers class af.shizuku.manager.database.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
