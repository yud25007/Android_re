-keepattributes *Annotation*, InnerClasses, Signature, RuntimeVisible*Annotation*
-dontnote kotlinx.serialization.**

# kotlinx.serialization：保留生成的 serializer 与 $$serializer 类
-keepclassmembers class com.agent.mobile.** {
    *** Companion;
}
-keepclasseswithmembers class com.agent.mobile.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.agent.mobile.**$$serializer { *; }

# 枚举 / 数据类字段名
-keepclassmembers enum com.agent.mobile.** {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
