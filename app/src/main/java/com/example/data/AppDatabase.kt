package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        User::class,
        Session::class,
        Habit::class,
        HabitLog::class,
        HabitDayOff::class,
        BiopsychMetric::class,
        Goal::class,
        GoalMilestone::class,
        Task::class,
        ScheduleEvent::class,
        EnergyLog::class,
        JournalEntry::class
    ],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun userDao(): UserDao
    abstract fun habitDao(): HabitDao
    abstract fun metricDao(): MetricDao
    abstract fun goalDao(): GoalDao
    abstract fun taskDao(): TaskDao
    abstract fun eventDao(): EventDao
    abstract fun journalDao(): JournalDao
    abstract fun energyDao(): EnergyDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Version 1 to 2 migrations if any
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Version 2 to 3 migrations if any
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `energy_logs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `user_id` INTEGER NOT NULL,
                        `date` TEXT NOT NULL,
                        `time` TEXT NOT NULL,
                        `level` INTEGER NOT NULL,
                        `context` TEXT,
                        `created_at` TEXT NOT NULL,
                        FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_energy_logs_user_id_date` ON `energy_logs` (`user_id`, `date`)")

                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `journal_entries` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `user_id` INTEGER NOT NULL,
                        `date` TEXT NOT NULL,
                        `content` TEXT NOT NULL,
                        `gratitude` TEXT,
                        `stressors` TEXT,
                        `wins` TEXT,
                        `created_at` TEXT NOT NULL,
                        FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_journal_entries_user_id_date` ON `journal_entries` (`user_id`, `date`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("""
                    CREATE TABLE IF NOT EXISTS `habit_day_offs` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `user_id` INTEGER NOT NULL,
                        `habit_id` INTEGER,
                        `date` TEXT NOT NULL,
                        `excuse` TEXT NOT NULL,
                        `created_at` TEXT NOT NULL,
                        FOREIGN KEY(`user_id`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                """.trimIndent())
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_day_offs_user_id_date_habit_id` ON `habit_day_offs` (`user_id`, `date`, `habit_id`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_habit_day_offs_user_id_date` ON `habit_day_offs` (`user_id`, `date`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `goal_milestones` ADD COLUMN `depends_on_milestone_id` INTEGER DEFAULT NULL")
                db.execSQL("ALTER TABLE `goal_milestones` ADD COLUMN `status` TEXT NOT NULL DEFAULT 'IN_PROGRESS'")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "cognitive_copilot_database"
                )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6)
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
