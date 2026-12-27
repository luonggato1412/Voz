# ==============================================================================
# VozReader R8 / ProGuard Rules (Phase 6 Release Optimization)
# ==============================================================================

# --- Kotlinx Serialization ---
-keepattributes *Annotation*, InnerClasses, Signature
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}

-keep,includedescriptorclasses class com.vozreader.**$$serializer { *; }
-keepclassmembers class com.vozreader.** {
    *** Companion;
}
-keepclasseswithmembers class com.vozreader.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep @kotlinx.serialization.Serializable class com.vozreader.** { *; }

# --- Jsoup HTML Parser ---
-keep public class org.jsoup.** {
    public *;
}
-dontwarn org.jsoup.**

# --- OkHttp 4, Okio & DNS-over-HTTPS ---
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
-keepnames class okhttp3.internal.publicsuffix.PublicSuffixDatabase

# --- Room Database & Entities ---
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class com.vozreader.data.local.db.** { *; }
-keep @androidx.room.Dao interface com.vozreader.data.local.db.** { *; }
-dontwarn androidx.room.paging.**

# --- Coil 3 ---
-dontwarn coil3.**
