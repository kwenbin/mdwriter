# 默认不混淆；需要时保留 Markwon / Room 生成类
-keep class io.noties.markwon.** { *; }
-keep class * extends androidx.room.RoomDatabase
