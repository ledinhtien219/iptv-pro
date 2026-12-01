# Keep Kotlinx Serialization models & generated serializers
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.turboiptv.app.model.**$$serializer { *; }
-keepclassmembers class com.turboiptv.app.model.** {
    *** Companion;
}
-keepclasseswithmembers class com.turboiptv.app.model.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep class com.turboiptv.app.model.** { *; }
-keep class com.turboiptv.app.data.DiscoveryCatalogItem { *; }

# Keep Media3 / ExoPlayer classes referenced via reflection
-keep class androidx.media3.** { *; }
-dontwarn androidx.media3.**

# OkHttp / Okio
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Coil
-dontwarn coil.**
