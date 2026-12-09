# 保留 Room 与序列化所需的类
-keepattributes *Annotation*
-keep class com.sparkbox.data.** { *; }
-keep class com.sparkbox.domain.** { *; }
-keep class com.sparkbox.backup.** { *; }
-keepclassmembers class com.sparkbox.backup.** { *; }
-keep class com.sparkbox.diag.** { *; }
