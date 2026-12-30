# App Kotlin/Compose, Jsoup, Room e Media3.
-dontwarn org.slf4j.**
-dontwarn okhttp3.**
-dontwarn org.jspecify.annotations.**
-keep class org.jsoup.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase
-dontwarn androidx.room.paging.**

# Media3 / ExoPlayer
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# Logs de debug/verbose não devem existir no APK de release.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
