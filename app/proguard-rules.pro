# Rust jadro vola metody podle nazvu tridy a metody (JNI), nesmi se prejmenovat ani odstranit.
-keep class cz.reallyfast.RustBridge { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}

# Vosk a JNA se volaji z nativniho kodu podle jmen.
-keep class org.vosk.** { *; }
-keep class com.sun.jna.** { *; }
-dontwarn java.awt.**
