# ProGuard / R8 rules for OBD Clean

# Keep ViewModel constructor instantiated via AndroidViewModelFactory
-keep class com.obdclean.app.viewmodel.ObdViewModel {
    public <init>(android.app.Application);
}

# Keep Foreground Service referenced by AndroidManifest
-keep class com.obdclean.app.service.ObdForegroundService { *; }

# Keep enums and models persisted/serialized by name
-keepclassmembers enum com.obdclean.app.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}

# Suppress harmless warnings
-dontwarn androidx.datastore.**
