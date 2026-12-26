# Keep AIDL and Shizuku UserService entry points
-keep class com.pico.calcvault.IShellHideService** { *; }
-keep class com.pico.calcvault.backend.ShellHideService { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**
