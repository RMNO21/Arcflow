package com.example.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {
    @Query("SELECT * FROM users WHERE username = :username LIMIT 1")
    suspend fun getUserByUsername(username: String): User?

    @Query("SELECT * FROM users WHERE id = :id LIMIT 1")
    suspend fun getUserById(id: Int): User?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: User): Long

    @Update
    suspend fun updateUser(user: User)

    // Session Management
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: Session)

    @Query("SELECT * FROM sessions WHERE token = :token LIMIT 1")
    suspend fun getSessionByToken(token: String): Session?

    @Query("DELETE FROM sessions WHERE token = :token")
    suspend fun deleteSessionByToken(token: String)

    @Query("DELETE FROM sessions WHERE user_id = :userId")
    suspend fun deleteSessionsByUserId(userId: Int)
}

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits WHERE user_id = :userId AND active = 1 ORDER BY id DESC")
    fun getActiveHabits(userId: Int): Flow<List<Habit>>

    @Query("SELECT * FROM habits WHERE user_id = :userId ORDER BY id DESC")
    fun getAllHabits(userId: Int): Flow<List<Habit>>

    @Query("SELECT * FROM habits WHERE id = :id LIMIT 1")
    suspend fun getHabitById(id: Int): Habit?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabit(habit: Habit): Long

    @Update
    suspend fun updateHabit(habit: Habit)

    // Habit Logs
    @Query("SELECT * FROM habit_logs WHERE user_id = :userId AND date >= :fromDate ORDER BY date DESC")
    fun getHabitLogsFromDate(userId: Int, fromDate: String): Flow<List<HabitLog>>

    @Query("SELECT * FROM habit_logs WHERE user_id = :userId ORDER BY date DESC")
    fun getAllHabitLogs(userId: Int): Flow<List<HabitLog>>

    @Query("SELECT * FROM habit_logs WHERE user_id = :userId AND habit_id = :habitId AND date = :date LIMIT 1")
    suspend fun getHabitLog(userId: Int, habitId: Int, date: String): HabitLog?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHabitLog(habitLog: HabitLog): Long

    @Query("DELETE FROM habit_logs WHERE id = :id")
    suspend fun deleteHabitLogById(id: Int)

    // Habit Day Offs
    @Query("SELECT * FROM habit_day_offs WHERE user_id = :userId ORDER BY date DESC")
    fun getAllDayOffs(userId: Int): Flow<List<HabitDayOff>>

    @Query("SELECT * FROM habit_day_offs WHERE user_id = :userId AND date = :date")
    suspend fun getDayOffsForDate(userId: Int, date: String): List<HabitDayOff>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDayOff(dayOff: HabitDayOff): Long

    @Query("DELETE FROM habit_day_offs WHERE id = :id")
    suspend fun deleteDayOffById(id: Int)

    @Query("DELETE FROM habit_day_offs WHERE user_id = :userId AND date = :date")
    suspend fun deleteDayOffsForDate(userId: Int, date: String)
}

@Dao
interface MetricDao {
    @Query("SELECT * FROM biopsych_metrics WHERE user_id = :userId ORDER BY date ASC")
    fun getAllMetrics(userId: Int): Flow<List<BiopsychMetric>>

    @Query("SELECT * FROM biopsych_metrics WHERE user_id = :userId AND date >= :fromDate ORDER BY date ASC")
    fun getMetricsFromDate(userId: Int, fromDate: String): Flow<List<BiopsychMetric>>

    @Query("SELECT * FROM biopsych_metrics WHERE user_id = :userId AND date = :date LIMIT 1")
    suspend fun getMetricByDate(userId: Int, date: String): BiopsychMetric?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMetric(metric: BiopsychMetric): Long
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals WHERE user_id = :userId ORDER BY id DESC")
    fun getGoals(userId: Int): Flow<List<Goal>>

    @Query("SELECT * FROM goals WHERE user_id = :userId")
    suspend fun getGoalsList(userId: Int): List<Goal>

    @Query("SELECT * FROM goals WHERE id = :id LIMIT 1")
    suspend fun getGoalById(id: Int): Goal?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: Goal): Long

    @Update
    suspend fun updateGoal(goal: Goal)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun deleteGoalById(id: Int)

    // Milestones
    @Query("SELECT * FROM goal_milestones WHERE goal_id = :goalId ORDER BY order_index ASC, id ASC")
    fun getMilestonesForGoal(goalId: Int): Flow<List<GoalMilestone>>

    @Query("SELECT * FROM goal_milestones WHERE goal_id = :goalId ORDER BY order_index ASC, id ASC")
    suspend fun getMilestonesList(goalId: Int): List<GoalMilestone>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMilestone(milestone: GoalMilestone): Long

    @Update
    suspend fun updateMilestone(milestone: GoalMilestone)

    @Query("DELETE FROM goal_milestones WHERE id = :id")
    suspend fun deleteMilestoneById(id: Int)

    @Query("DELETE FROM goal_milestones WHERE goal_id = :goalId")
    suspend fun deleteMilestonesByGoalId(goalId: Int)

    @Query("DELETE FROM goal_milestones WHERE parent_id = :parentId")
    suspend fun deleteMilestonesByParentId(parentId: Int)

    @Query("SELECT * FROM goal_milestones WHERE id = :id LIMIT 1")
    suspend fun getMilestoneById(id: Int): GoalMilestone?
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks WHERE user_id = :userId ORDER BY id DESC")
    fun getAllTasks(userId: Int): Flow<List<Task>>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getTaskById(id: Int): Task?

    @Query("SELECT * FROM tasks WHERE milestone_id = :milestoneId LIMIT 1")
    suspend fun getTaskByMilestoneId(milestoneId: Int): Task?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTask(task: Task): Long

    @Update
    suspend fun updateTask(task: Task)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTaskById(id: Int)

    @Query("DELETE FROM tasks WHERE goal_id = :goalId")
    suspend fun deleteTasksByGoalId(goalId: Int)

    @Query("DELETE FROM tasks WHERE milestone_id = :milestoneId")
    suspend fun deleteTasksByMilestoneId(milestoneId: Int)

    @Query("DELETE FROM tasks WHERE milestone_id IN (:milestoneIds)")
    suspend fun deleteTasksByMilestoneIds(milestoneIds: List<Int>)
}

@Dao
interface EventDao {
    @Query("SELECT * FROM schedule_events WHERE user_id = :userId ORDER BY date ASC, start_time ASC")
    fun getAllEvents(userId: Int): Flow<List<ScheduleEvent>>

    @Query("SELECT * FROM schedule_events WHERE user_id = :userId AND date = :date ORDER BY start_time ASC")
    fun getEventsByDate(userId: Int, date: String): Flow<List<ScheduleEvent>>

    @Query("SELECT * FROM schedule_events WHERE user_id = :userId AND date BETWEEN :fromDate AND :toDate ORDER BY date ASC, start_time ASC")
    fun getEventsRange(userId: Int, fromDate: String, toDate: String): Flow<List<ScheduleEvent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: ScheduleEvent): Long

    @Query("DELETE FROM schedule_events WHERE id = :id")
    suspend fun deleteEventById(id: Int)
}

@Dao
interface JournalDao {
    @Query("SELECT * FROM journal_entries WHERE user_id = :userId ORDER BY date DESC")
    fun getAllJournals(userId: Int): Flow<List<JournalEntry>>

    @Query("SELECT * FROM journal_entries WHERE user_id = :userId AND date = :date LIMIT 1")
    suspend fun getJournalByDate(userId: Int, date: String): JournalEntry?

    @Query("SELECT * FROM journal_entries WHERE user_id = :userId AND date >= :fromDate ORDER BY date DESC")
    fun getJournalsFromDate(userId: Int, fromDate: String): Flow<List<JournalEntry>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertJournal(journal: JournalEntry): Long

    @Update
    suspend fun updateJournal(journal: JournalEntry)
}

@Dao
interface EnergyDao {
    @Query("SELECT * FROM energy_logs WHERE user_id = :userId ORDER BY date DESC, time DESC")
    fun getAllEnergyLogs(userId: Int): Flow<List<EnergyLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEnergyLog(log: EnergyLog): Long
}
