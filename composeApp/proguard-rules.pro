-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}
-keep,includedescriptorclasses class io.freeflix.tv.data.model.** { *; }
-keep,includedescriptorclasses class io.freeflix.tv.data.prefs.** { *; }
-keep,includedescriptorclasses class io.freeflix.tv.data.api.** { *; }
-keep,includedescriptorclasses class io.freeflix.tv.data.domain.** { *; }
-keepclassmembers class * {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class **$$serializer { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn javax.annotation.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
