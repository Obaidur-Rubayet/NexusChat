# Add project specific ProGuard rules here.
# You can control the set of applied configuration files using the
# proguardFiles setting in build.gradle.

# Strip all android.util.Log calls in production/release builds (CWE-532)
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
}

# Keep Firestore data models and no-arg constructors for serialization
-keep class com.example.model.** { *; }
-keepnames class com.example.model.**
