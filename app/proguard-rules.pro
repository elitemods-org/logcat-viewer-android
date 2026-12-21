# Shizuku user service runs in a separate app_process; it is created by
# reflection and loaded by its class name. Keep the class, its constructor, the
# AIDL interface and all nested Stub/Proxy classes.
-keep class com.logcatviewer.mobile.LogcatUserService { public <init>(); *; }
-keep class com.logcatviewer.mobile.ILogcatUserService { *; }
-keep class com.logcatviewer.mobile.ILogcatUserService$* { *; }

# Shizuku's ContentProvider is declared in the manifest and initialized by the
# framework; keep it even though R8 usually keeps manifest components.
-keep class rikka.shizuku.ShizukuProvider { *; }

# Keep the source file/line information so release crash reports remain useful.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
