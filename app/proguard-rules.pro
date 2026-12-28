# Keep stack trace line numbers for crash debugging
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Strip verbose/debug logs in release builds
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
}

# kotlinx.serialization
-keepattributes RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.oqba26.monthlypaymentapp.**$$serializer { *; }
-keepclassmembers class com.oqba26.monthlypaymentapp.** {
    *** Companion;
}
-keepclasseswithmembers class com.oqba26.monthlypaymentapp.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# App models & DTOs serialized over network / Room / Backup JSON
-keep class com.oqba26.monthlypaymentapp.data.model.** { *; }
-keep class com.oqba26.monthlypaymentapp.data.remote.** { *; }
-keep class com.oqba26.monthlypaymentapp.utils.UpdateInfo { *; }
-keep class com.oqba26.monthlypaymentapp.viewmodel.ApiModelsKt { *; }
-keep class saman.zamani.persiandate.** { *; }

# Room
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Ktor / OkHttp / Coroutines warnings
-dontwarn io.ktor.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**
-dontwarn okio.**
-dontwarn okhttp3.**
-dontwarn kotlinx.atomicfu.**
-dontwarn kotlin.reflect.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# Firebase Messaging / Play Services
-keep class com.oqba26.monthlypaymentapp.core.notification.PaymentFcmService { *; }
