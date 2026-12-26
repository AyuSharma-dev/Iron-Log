package com.ironlog.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        WorkoutEntity::class,
        WorkoutExerciseEntity::class,
        SetEntryEntity::class,
        CustomExerciseEntity::class,
        TemplateEntity::class,
        TemplateExerciseEntity::class,
        DayMarkEntity::class
    ],
    version = 3,
    exportSchema = true
)
abstract class IronLogDatabase : RoomDatabase() {

    abstract fun workoutDao(): WorkoutDao

    companion object {
        @Volatile
        private var instance: IronLogDatabase? = null

        /**
         * v1 -> v2: workout templates. Written by hand rather than as a Room
         * AutoMigration because the generated one rebuilds the `workouts` table
         * (DROP + recreate), and dropping it would cascade-delete every logged
         * exercise and set. ALTER TABLE ADD COLUMN leaves existing rows untouched.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `workouts` ADD COLUMN `templateId` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_workouts_templateId` ON `workouts` (`templateId`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `workout_templates` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `template_exercises` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`templateId` INTEGER NOT NULL, " +
                        "`exerciseKey` TEXT NOT NULL, " +
                        "`exerciseName` TEXT NOT NULL, " +
                        "`bodyPart` TEXT NOT NULL, " +
                        "`equipment` TEXT NOT NULL, " +
                        "`isCardio` INTEGER NOT NULL, " +
                        "`position` INTEGER NOT NULL, " +
                        "FOREIGN KEY(`templateId`) REFERENCES `workout_templates`(`id`) " +
                        "ON UPDATE NO ACTION ON DELETE CASCADE )"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_template_exercises_templateId` " +
                        "ON `template_exercises` (`templateId`)"
                )
            }
        }

        /** v2 -> v3: travel / rest day marks. A brand-new table, so nothing existing is touched. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `day_marks` (" +
                        "`date` TEXT NOT NULL, " +
                        "`kind` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`date`))"
                )
            }
        }

        fun get(context: Context): IronLogDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    IronLogDatabase::class.java,
                    "ironlog.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    // No destructive-migration fallback on purpose: a schema change
                    // should fail loudly rather than silently wipe real training logs.
                    .build()
                    .also { instance = it }
            }
    }
}
