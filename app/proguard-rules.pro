# Keep Garmin FIT SDK ExerciseName lookup methods accessed via reflection
-keep class com.garmin.fit.*ExerciseName {
    public static java.lang.String getStringFromValue(java.lang.Integer);
}
