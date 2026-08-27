# ProGuard & R8 Optimization Rules for DatMatcher

-allowaccessmodification
-optimizationpasses 5

# Keep Kotlin metadata and annotations
-keepattributes *Annotation*, Signature, InnerClasses, EnclosingMethod
-keepclassmembers enum * { *; }

# Keep ViewModel constructors (needed for ViewModelProvider.Factory)
-keep class * extends androidx.lifecycle.ViewModel {
    <init>(...);
}
-keep class * extends androidx.lifecycle.AndroidViewModel {
    <init>(...);
}

# Keep Room Database, open helper, and DAO classes (Required for Room reflection lookup)
-keep class * extends androidx.room.RoomDatabase {
    <init>();
}
-keep class com.anas.datmatcher.data.database.** { *; }
-keep @androidx.room.Entity class * { *; }
-keep @androidx.room.Dao interface * { *; }

# Keep DatMatcher Entity & Model classes (needed for Room and JSON mapping)
-keep class com.anas.datmatcher.data.database.entity.** { *; }
-keep class com.anas.datmatcher.matching.model.** { *; }
-keep class com.anas.datmatcher.presentation.viewmodel.** { *; }

# Keep line numbers for crash analysis
-keepattributes SourceFile, LineNumberTable



