# Created by name at runtime
-keep class * extends androidx.room.RoomDatabase { <init>(...); }
-keep class * extends androidx.work.InputMerger { <init>(...); }
-keep class * extends androidx.work.ListenableWorker { <init>(...); }

# Readable crash reports, the app is open source anyway
-dontobfuscate
-keepattributes SourceFile,LineNumberTable
