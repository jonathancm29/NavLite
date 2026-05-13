# Room rules
-keep @androidx.room.Entity class *
-keepclassmembers class * {
  @androidx.room.Database *;
  @androidx.room.Dao *;
  @androidx.room.Entity *;
}

# Mapbox rules
-keep class com.mapbox.** { *; }
-dontwarn com.mapbox.**

# OpenCSV rules
-keep class com.opencsv.** { *; }
-dontwarn com.opencsv.**
