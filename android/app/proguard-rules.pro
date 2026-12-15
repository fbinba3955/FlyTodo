# FlyTodo Release R8 / ProGuard 规则
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod, SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Kotlinx Serialization（保留 @Serializable 模型、Companion 与生成序列化器）
-keep,includedescriptorclasses class com.flytodo.android.core.model.** { *; }
-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class * {
    public static kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.flytodo.android.**$$serializer { *; }
-keepclassmembers class com.flytodo.android.** {
    *** Companion;
}
-keepclasseswithmembers class com.flytodo.android.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-dontwarn kotlinx.serialization.**

# Retrofit 接口签名保留（防止 R8 裁剪动态代理方法）
-keep,allowobfuscation,allowshrinking interface com.flytodo.android.core.network.FlyTodoApi
-keepclassmembers,allowshrinking interface com.flytodo.android.core.network.FlyTodoApi {
    <methods>;
}

# WorkManager 后台 Worker 反射构造函数保留
-keep class * extends androidx.work.CoroutineWorker {
    public <init>(android.content.Context, androidx.work.WorkerParameters);
}

# Release 包移除调试日志
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
}
