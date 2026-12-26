# Keep AIDL and Shizuku UserService entry points
-keep class com.pico.calcvault.IShellHideService** { *; }
-keep class com.pico.calcvault.backend.ShellHideService { *; }
-keep class rikka.shizuku.** { *; }

# Built-in Wireless ADB (libadb-android, Conscrypt, sun-security-android)
-keep class io.github.muntashirakon.adb.** { *; }
-keep class io.github.muntashirakon.crypto.** { *; }
-keep class org.conscrypt.** { *; }
-keepclasseswithmembernames class org.conscrypt.** {
    native <methods>;
}
-keep class android.sun.security.** { *; }
-keep class sun.security.** { *; }
-keep class com.pico.calcvault.backend.CalcVaultAdbManager { *; }

-dontwarn android.sun.security.**
-dontwarn sun.security.**
-dontwarn org.conscrypt.**
-dontwarn io.github.muntashirakon.**
-dontwarn rikka.shizuku.**
