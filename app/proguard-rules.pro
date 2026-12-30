# Add project specific ProGuard rules here.
# Keep Kotlinx Serialization runtime metadata
-keepattributes *Annotation*, InnerClasses
-dontnote kotlinx.serialization.AnnotationsKt

-keepclassmembers class kotlinx.serialization.json.** {
    *** Companion;
}
-keepclasseswithmembers class kotlinx.serialization.json.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keep,includedescriptorclasses class com.soumen.inventorypro.**$$serializer { *; }
-keepclassmembers class com.soumen.inventorypro.** {
    *** Companion;
}
-keepclasseswithmembers class com.soumen.inventorypro.** {
    kotlinx.serialization.KSerializer serializer(...);
}

# Keep Room database entities & generated implementations
-keep class * extends androidx.room.RoomDatabase { *; }
-keep @androidx.room.Entity class com.soumen.inventorypro.** { *; }
-keep class com.soumen.inventorypro.core.database.** { *; }
-keep class com.soumen.inventorypro.core.model.** { *; }

# Keep enum names used in Room TypeConverters and serialization
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
