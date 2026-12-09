# Keep Garmin FIT SDK ExerciseName lookup methods accessed via reflection
-keep class com.garmin.fit.*ExerciseName {
    public static java.lang.String getStringFromValue(java.lang.Integer);
}
-keep class com.garmin.fit.ExerciseCategory {
    public static java.lang.String getStringFromValue(java.lang.Integer);
}

# Keep BackupAgent instantiated by Android framework
-keep public class com.strengthjournal.app.data.backup.StrengthJournalBackupAgent
