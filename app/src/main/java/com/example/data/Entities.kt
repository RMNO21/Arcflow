package com.example.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [Index(value = ["username"], unique = true)]
)
data class User(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val username: String,
    @ColumnInfo(name = "password_hash") val passwordHash: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "sessions",
    indices = [
        Index(value = ["token"], unique = true),
        Index(value = ["user_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Session(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val token: String,
    @ColumnInfo(name = "expires_at") val expiresAt: String,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "habits",
    indices = [Index(value = ["user_id"])],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val name: String,
    val description: String?,
    val category: String = "OTHER", // HEALTH, MIND, WORK, SOCIAL, FINANCE, OTHER
    @ColumnInfo(name = "is_time_based") val isTimeBased: Boolean = true,
    @ColumnInfo(name = "target_duration") val targetDuration: Int = 30, // in minutes
    @ColumnInfo(name = "baseline_duration") val baselineDuration: Int = 10, // in minutes
    val color: String = "#d0bcff",
    val active: Boolean = true,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "habit_logs",
    indices = [
        Index(value = ["user_id", "habit_id", "date"], unique = true),
        Index(value = ["habit_id"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Habit::class,
            parentColumns = ["id"],
            childColumns = ["habit_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class HabitLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    @ColumnInfo(name = "habit_id") val habitId: Int,
    val date: String, // YYYY-MM-DD
    val duration: Int = 0, // in minutes
    val status: String = "FULL", // FULL, MINIMUM, FORGIVEN
    val notes: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "habit_day_offs",
    indices = [
        Index(value = ["user_id", "date", "habit_id"]),
        Index(value = ["user_id", "date"])
    ],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class HabitDayOff(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    @ColumnInfo(name = "habit_id") val habitId: Int? = null, // null means all habits
    val date: String, // YYYY-MM-DD
    val excuse: String, // Reason / excuse for taking day off
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "biopsych_metrics",
    indices = [Index(value = ["user_id", "date"], unique = true)],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class BiopsychMetric(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val date: String, // YYYY-MM-DD
    @ColumnInfo(name = "chronotype_score") val chronotypeScore: Int, // 1-10
    @ColumnInfo(name = "sleep_quality") val sleepQuality: Int, // 1-10
    @ColumnInfo(name = "sleep_hours") val sleepHours: Double, // 0-24
    @ColumnInfo(name = "post_task_fatigue") val postTaskFatigue: Int, // 1-10
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "goals",
    indices = [Index(value = ["user_id"])],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val title: String,
    val description: String?,
    val type: String = "SHORT_TERM", // SHORT_TERM, LONG_TERM
    val category: String = "Others", // HEALTH, MIND, WORK, SOCIAL, FINANCE, OTHERS
    @ColumnInfo(name = "target_date") val targetDate: String?,
    val status: String = "ACTIVE", // ACTIVE, ACHIEVED, ABANDONED
    val progress: Int = 0, // 0-100
    val color: String = "#d0bcff",
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "goal_milestones",
    indices = [Index(value = ["goal_id"])],
    foreignKeys = [
        ForeignKey(
            entity = Goal::class,
            parentColumns = ["id"],
            childColumns = ["goal_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class GoalMilestone(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "goal_id") val goalId: Int,
    @ColumnInfo(name = "parent_id") val parentId: Int? = null,
    @ColumnInfo(name = "depends_on_milestone_id") val dependsOnMilestoneId: Int? = null,
    val title: String,
    val description: String?,
    @ColumnInfo(name = "target_date") val targetDate: String?,
    @ColumnInfo(name = "due_time") val dueTime: String? = null,
    val completed: Boolean = false,
    val status: String = "IN_PROGRESS", // "IN_PROGRESS", "NOT_STARTED", "PAUSED", "COMPLETED"
    @ColumnInfo(name = "completed_at") val completedAt: String? = null,
    @ColumnInfo(name = "task_id") val taskId: Int? = null,
    @ColumnInfo(name = "dependency_type") val dependencyType: String = "SEQUENTIAL", // "PARALLEL" or "SEQUENTIAL"
    @ColumnInfo(name = "order_index") val orderIndex: Int = 0,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "tasks",
    indices = [Index(value = ["user_id"])],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class Task(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val title: String,
    val description: String? = null,
    val status: String = "TODO", // TODO, IN_PROGRESS, DONE, CANCELLED
    val priority: String = "MEDIUM", // LOW, MEDIUM, HIGH, URGENT
    @ColumnInfo(name = "due_date") val dueDate: String? = null,
    @ColumnInfo(name = "due_time") val dueTime: String? = null,
    @ColumnInfo(name = "repeat_type") val repeatType: String? = null, // NONE, DAILY, SPECIFIC_DAY, MONTHLY
    @ColumnInfo(name = "repeat_day_of_week") val repeatDayOfWeek: String? = null,
    @ColumnInfo(name = "set_duration_enabled") val setDurationEnabled: Boolean = false,
    @ColumnInfo(name = "estimated_minutes") val estimatedMinutes: Int? = null,
    @ColumnInfo(name = "actual_minutes") val actualMinutes: Int? = null,
    @ColumnInfo(name = "habit_id") val habitId: Int? = null,
    @ColumnInfo(name = "goal_id") val goalId: Int? = null,
    @ColumnInfo(name = "milestone_id") val milestoneId: Int? = null,
    val category: String = "OTHER", // HEALTH, MIND, WORK, SOCIAL, FINANCE, OTHER
    val tags: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String,
    @ColumnInfo(name = "completed_at") val completedAt: String? = null
)

@Entity(
    tableName = "schedule_events",
    indices = [Index(value = ["user_id"])],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class ScheduleEvent(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val title: String,
    val description: String?,
    val date: String, // YYYY-MM-DD
    @ColumnInfo(name = "start_time") val startTime: String, // HH:MM
    @ColumnInfo(name = "end_time") val endTime: String, // HH:MM
    val type: String = "OTHER", // FOCUS, MEETING, BREAK, HABIT, TASK, OTHER
    @ColumnInfo(name = "habit_id") val habitId: Int?,
    @ColumnInfo(name = "task_id") val taskId: Int?,
    val color: String?,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "energy_logs",
    indices = [Index(value = ["user_id", "date"])]
)
data class EnergyLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val date: String, // YYYY-MM-DD
    val time: String, // HH:MM
    @ColumnInfo(name = "energy_level") val energyLevel: Int, // 1-10
    val notes: String?,
    @ColumnInfo(name = "created_at") val createdAt: String
)

@Entity(
    tableName = "journal_entries",
    indices = [Index(value = ["user_id", "date"], unique = true)],
    foreignKeys = [
        ForeignKey(
            entity = User::class,
            parentColumns = ["id"],
            childColumns = ["user_id"],
            onDelete = ForeignKey.CASCADE
        )
    ]
)
data class JournalEntry(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    @ColumnInfo(name = "user_id") val userId: Int,
    val date: String, // YYYY-MM-DD
    val energy: Int? = null, // 1-10
    @ColumnInfo(name = "energy_note") val energyNote: String? = null,
    val mood: Int? = null, // 1-10
    @ColumnInfo(name = "mood_note") val moodNote: String? = null,
    val productivity: Int? = null, // 1-10
    @ColumnInfo(name = "productivity_note") val productivityNote: String? = null,
    @ColumnInfo(name = "sleep_quality") val sleepQuality: Int? = null, // 1-10
    @ColumnInfo(name = "sleep_start_time") val sleepStartTime: String? = null, // HH:MM
    @ColumnInfo(name = "sleep_end_time") val sleepEndTime: String? = null, // HH:MM
    val reflections: String? = null,
    val gratitude: String? = null,
    val worries: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: String
)

