# Keep NavWatch Bridge and Huawei Wear Engine IPC classes intact
-keep class com.navwatch.bridge.** { *; }
-keep class com.huawei.** { *; }
-dontwarn com.huawei.**
