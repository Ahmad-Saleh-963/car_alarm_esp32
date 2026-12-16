# Add project specific ProGuard rules here.
# You can use the override options below if your application is using libraries that do not
# play well with ProGuard rules.

# OkHttp
-dontwarn okhttp3.**
-dontwarn okio.**
-keepattributes Signature
-keepattributes *Annotation*

# JSON / Gson / Serialization
-keep class org.json.** { *; }

# Compose & Lifecycle
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-keepclassmembers public class * extends androidx.lifecycle.ViewModel {
    <init>();
}
