# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   http://developer.android.com/guide/developing/tools/proguard.html

# Preserve line number information for debugging stack traces.
-keepattributes SourceFile,LineNumberTable

# If you keep the line number information, uncomment this to
# hide the original source file name.
#-renamesourcefileattribute SourceFile

# ── Firebase ──────────────────────────────────────────────
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**
-keep class com.google.android.gms.** { *; }
-dontwarn com.google.android.gms.**

# ── Gson ──────────────────────────────────────────────────
-keepattributes Signature
-keepattributes *Annotation*
-keep class com.google.gson.** { *; }
-keep class * implements com.google.gson.TypeAdapterFactory
-keep class * implements com.google.gson.JsonSerializer
-keep class * implements com.google.gson.JsonDeserializer

# ── App Models (prevent stripping data classes) ───────────
-keep class com.kishan.trackeasy.models.** { *; }
-keep class com.kishan.trackeasy.UserData { *; }

# ── ML Kit OCR ────────────────────────────────────────────
-keep class com.google.mlkit.** { *; }
-dontwarn com.google.mlkit.**

# ── Coil (image loading) ─────────────────────────────────
-dontwarn coil.**

# ── libphonenumber ────────────────────────────────────────
-keep class com.google.i18n.phonenumbers.** { *; }
-dontwarn com.google.i18n.phonenumbers.**

# ── Kotlin Coroutines ─────────────────────────────────────
-dontwarn kotlinx.coroutines.**

# ── AdMob ─────────────────────────────────────────────────
-keep class com.google.android.gms.ads.** { *; }