# Keep Kotlinx Serialization models, Money/Tasks/Mess Vault DTOs & Full Backup bundles
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt
-keepclassmembers class kotlinx.serialization.json.** { *** Companion; }
-keepclasseswithmembers class kotlinx.serialization.json.** { kotlinx.serialization.KSerializer serializer(...); }

-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
    @androidx.annotation.Keep *;
}

-keep,includedescriptorclasses class com.srm.academia.data.model.**$$serializer { *; }
-keep class com.srm.academia.data.model.** { *; }
-keepclassmembers class com.srm.academia.data.model.** { *** Companion; }
-keepclasseswithmembers class com.srm.academia.data.model.** { kotlinx.serialization.KSerializer serializer(...); }

-keep,includedescriptorclasses class com.srm.academia.data.local.**$$serializer { *; }
-keep class com.srm.academia.data.local.PortalBackendMode { *; }
-keep class com.srm.academia.data.local.PersistedCookieDto { *; }
-keep class com.srm.academia.data.local.PersistedCookieDto$Companion { *; }
-keep class com.srm.academia.data.local.Vault* { *; }
-keep class com.srm.academia.data.local.Vault*$Companion { *; }
-keep class com.srm.academia.data.local.Slate*Payload { *; }
-keep class com.srm.academia.data.local.Slate*Payload$Companion { *; }
-keep class com.srm.academia.data.local.SlatePreferencesBackup { *; }
-keep class com.srm.academia.data.local.SlatePreferencesBackup$Companion { *; }
-keep class com.srm.academia.data.local.SlateFullBackupBundle { *; }
-keep class com.srm.academia.data.local.SlateFullBackupBundle$** { *; }
-keep class com.srm.academia.data.local.ImportedSlateBackup { *; }
-keepclassmembers class com.srm.academia.data.local.Vault* { *; }
-keepclassmembers class com.srm.academia.data.local.Slate* { *** Companion; }
-keepclassmembers class com.srm.academia.data.local.Slate*Payload { *; }
-keepclassmembers class com.srm.academia.data.local.SlatePreferencesBackup { *; }
-keepclassmembers class com.srm.academia.data.local.SlateFullBackupBundle { *; }
-keepclasseswithmembers class com.srm.academia.data.local.** { kotlinx.serialization.KSerializer serializer(...); }
-keep class com.srm.academia.ui.components.**$$serializer { *; }
-keep class com.srm.academia.ui.components.InAppLogoMode { *; }
-keep class com.srm.academia.ui.components.LauncherIconMode { *; }
-keep class com.srm.academia.ui.components.DayOrderScheduleMode { *; }
-keep class com.srm.academia.ui.theme.AppearanceMode { *; }
-keep class com.srm.academia.ui.theme.ThemePreset { *; }
-keep,includedescriptorclasses class com.srm.academia.domain.ReminderCadence**$$serializer { *; }
-keep class com.srm.academia.domain.ReminderCadenceConfig { *; }
-keep class com.srm.academia.domain.ReminderCadenceConfig$Companion { *; }
-keep class com.srm.academia.domain.ReminderCadenceMode { *; }
-keepclassmembers class com.srm.academia.domain.ReminderCadence** { *** Companion; }
-keepclasseswithmembers class com.srm.academia.domain.ReminderCadence** { kotlinx.serialization.KSerializer serializer(...); }
-keep,includedescriptorclasses class com.srm.academia.domain.FacultyProfile$$serializer { *; }
-keep class com.srm.academia.domain.FacultyProfile { *; }

# Keep @JavascriptInterface bridge invoked from SRM WebView
-keepattributes JavascriptInterface
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keepclassmembers class com.srm.academia.ui.screens.PortalJsBridge { *; }

# Keep WorkManager worker, Widget providers, Receivers & Launcher aliases
-keep class com.srm.academia.data.remote.PortalSyncWorker { *; }
-keep class com.srm.academia.widgets.** extends android.appwidget.AppWidgetProvider { *; }
-keep class com.srm.academia.widgets.** extends android.content.BroadcastReceiver { *; }
-keep class com.srm.academia.notifications.** extends android.content.BroadcastReceiver { *; }

# Keep Room entities & DAOs
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class com.srm.academia.data.local.*Entity { *; }

# Strip verbose debug/info/verbose logs in R8 release
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}

# Jsoup & Tink/OkHttp optional compile-time annotations
-keeppackagenames org.jsoup.nodes
-dontwarn org.jsoup.**
-dontwarn okio.**
-dontwarn okhttp3.**
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi

# Keep Unbundled Play Services ML Kit OCR thin client & Tink crypto rules
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**
-dontwarn com.google.android.gms.internal.mlkit_vision_text_common.**
-dontwarn javax.annotation.**
