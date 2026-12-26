-keepclasseswithmembernames,includedescriptorclasses class * {
    native <methods>;
}

-keepclassmembers class * implements android.os.Parcelable {
    public static final android.os.Parcelable$Creator CREATOR;
}

-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

-assumenosideeffects class kotlin.jvm.internal.Intrinsics {
	public static void check*(...);
	public static void throw*(...);
}

-assumenosideeffects class java.util.Objects{
    ** requireNonNull(...);
}

-keepnames class af.shizuku.api.BinderContainer
-keepnames class rikka.shizuku.BinderContainer
-keepnames class moe.shizuku.api.BinderContainer
-keep class af.shizuku.api.BinderContainer { *; }
-keep class rikka.shizuku.BinderContainer { *; }
-keep class moe.shizuku.api.BinderContainer { *; }

-keep class rikka.hidden.compat.** { *; }

-keep class rikka.shizuku.server.ShizukuService {
    public static void main(java.lang.String[]);
}

-keep class af.shizuku.starter.ServiceStarter {
    public static void main(java.lang.String[]);
}

-keepnames class af.shizuku.manager.starter.NotRootedException

-keep class rikka.rish.** { *; }
-keep class rikka.shizuku.** { *; }
-keep class af.shizuku.manager.shell.** { *; }

-keep class moe.shizuku.manager.shell.Shell {
    public static void main(java.lang.String[], java.lang.String, android.os.IBinder, android.os.Handler);
}

-keep class moe.shizuku.server.** { *; }
-keep class af.shizuku.server.** { *; }

-keep public class af.shizuku.manager.settings.** extends androidx.fragment.app.Fragment {
    public <init>();
}

-keep class af.shizuku.manager.settings.CollapsiblePreferenceCategory {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class af.shizuku.manager.settings.GrayableIconSwitchPreference {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class af.shizuku.manager.settings.PlusNavPreference {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class af.shizuku.manager.settings.PlusFeaturePreference {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class af.shizuku.manager.settings.DiagnosticsDashboardPreference {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class af.shizuku.manager.settings.AppPickerPreference {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class af.shizuku.manager.settings.WirelessAdbPreference {
    public <init>(android.content.Context, android.util.AttributeSet);
}
-keep class af.shizuku.manager.settings.SegmentedControlPreference {
    public <init>(android.content.Context, android.util.AttributeSet);
}

-keep class * extends androidx.preference.Preference {
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
    public <init>(android.content.Context, android.util.AttributeSet, int, int);
}

-dontwarn org.koin.**
-keep class org.koin.** { *; }

-keep class * extends androidx.work.ListenableWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

-keep class * extends androidx.room.RoomDatabase { <init>(); }

-assumenosideeffects class android.util.Log {
    public static *** d(...);
}

-assumenosideeffects class af.shizuku.manager.utils.Logger {
    public *** d(...);
}

-assumenosideeffects class rikka.shizuku.server.util.Logger {
    public *** d(...);
}

-keep class af.shizuku.manager.**ViewModel { *; }
-keep class af.shizuku.manager.**ViewModel$* { *; }
-keep class af.shizuku.manager.home.HomeViewModel$Companion { *; }
-keep class * implements com.airbnb.mvrx.MavericksViewModelFactory { *; }
-keep class * extends com.airbnb.mvrx.MavericksViewModel { *; }
-keepclassmembers class * extends com.airbnb.mvrx.MavericksViewModel {
    public static ** Companion;
}

-keep interface com.airbnb.mvrx.** { *; }
-keep class com.airbnb.mvrx.** { *; }
-keepnames class com.airbnb.mvrx.** { *; }

-keep class * implements com.airbnb.mvrx.MavericksState { *; }
-keepclassmembers class * implements com.airbnb.mvrx.MavericksState { *; }

-keep class af.shizuku.manager.R$* { *; }
-keepclassmembers class **.R$* {
    public static <fields>;
}

-keep class com.google.android.play.core.integrity.** { *; }

-keep class af.shizuku.manager.ShizukuBackupAgent { *; }

-keep class af.shizuku.manager.utils.EmptyStateView { public <init>(android.content.Context, android.util.AttributeSet); }
-keep class af.shizuku.manager.home.changelog.TimelineRailView { public <init>(android.content.Context, android.util.AttributeSet); }

-keep class * extends androidx.preference.Preference {
    public <init>(android.content.Context, android.util.AttributeSet);
    public <init>(android.content.Context, android.util.AttributeSet, int);
    public <init>(android.content.Context, android.util.AttributeSet, int, int);
}

-dontwarn org.koin.**
-keep class org.koin.** { *; }

-keepattributes RuntimeVisibleAnnotations,RuntimeVisibleParameterAnnotations,AnnotationDefault

-dontwarn io.sentry.compose.**
-dontwarn androidx.compose.**

-dontwarn android.hardware.fingerprint.**

-dontwarn androidx.window.extensions.**
-dontwarn androidx.window.sidecar.**

-allowaccessmodification

-repackageclasses af.shizuku.r8
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
