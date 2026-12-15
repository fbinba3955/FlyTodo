# FlyTodo ProGuard rules
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keep class com.flytodo.android.core.model.** { *; }
-dontwarn kotlinx.serialization.**
