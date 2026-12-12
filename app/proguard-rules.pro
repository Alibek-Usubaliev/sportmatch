# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.
#
# For more details, see
#   https://developer.android.com/studio/build/shrink-code.html

# Retain metadata used by Kotlin serialization.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod

# If minification is enabled later, keep serializers generated for app models.
-keep class com.sportmatch.**$$serializer { *; }
-keepclasseswithmembers class com.sportmatch.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# If you are using Jetpack Compose, keep the following rules:
-keep class androidx.compose.** { *; }
-keep interface androidx.compose.** { *; }
-dontwarn androidx.compose.**

# Supabase
-keep class io.github.jan.supabase.** { *; }
-dontwarn io.github.jan.supabase.**

# Ktor
-keep class io.ktor.** { *; }
-dontwarn io.ktor.**

# Firebase
-keep class com.google.firebase.** { *; }
-dontwarn com.google.firebase.**