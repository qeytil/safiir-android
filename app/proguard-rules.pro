# Safiir proguard rules. Keep default Android/Compose rules.
# kotlinx.serialization
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.**
-keepclassmembers class com.safiir.android.** { *; }
