# Shizuku: Grant and Stats call Shizuku.newProcess by reflection; its binder classes come over IPC
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.**
-dontwarn moe.shizuku.**
