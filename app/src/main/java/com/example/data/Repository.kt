package com.example.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AppRepository(private val db: AppDatabase) {
    private val userDao = db.userDao()
    private val habitDao = db.habitDao()
    private val metricDao = db.metricDao()
    private val goalDao = db.goalDao()
    private val taskDao = db.taskDao()
    private val eventDao = db.eventDao()
    private val journalDao = db.journalDao()
    private val energyDao = db.energyDao()

    // --- User operations ---
    suspend fun getUserByUsername(username: String): User? = userDao.getUserByUsername(username)
    suspend fun getUserById(id: Int): User? = userDao.getUserById(id)
    suspend fun registerUser(user: User): Long = userDao.insertUser(user)

    // --- Session operations ---
    suspend fun insertSession(session: Session) = userDao.insertSession(session)
    suspend fun getSessionByToken(token: String): Session? = userDao.getSessionByToken(token)
    suspend fun deleteSessionByToken(token: String) = userDao.deleteSessionByToken(token)
    suspend fun deleteSessionsByUserId(userId: Int) = userDao.deleteSessionsByUserId(userId)

    // --- Habit operations ---
    fun getActiveHabits(userId: Int): Flow<List<Habit>> = habitDao.getActiveHabits(userId)
    fun getAllHabits(userId: Int): Flow<List<Habit>> = habitDao.getAllHabits(userId)
    suspend fun getHabitById(id: Int): Habit? = habitDao.getHabitById(id)
    suspend fun insertHabit(habit: Habit): Long = habitDao.insertHabit(habit)
    suspend fun updateHabit(habit: Habit) = habitDao.updateHabit(habit)
    suspend fun deleteHabit(habitId: Int) {
        val habit = habitDao.getHabitById(habitId)
        if (habit != null) {
            // Soft delete - set active = false
            habitDao.updateHabit(habit.copy(active = false))
        }
    }

    // --- Habit Log operations ---
    fun getHabitLogsFromDate(userId: Int, fromDate: String): Flow<List<HabitLog>> = 
        habitDao.getHabitLogsFromDate(userId, fromDate)
    fun getAllHabitLogs(userId: Int): Flow<List<HabitLog>> = habitDao.getAllHabitLogs(userId)
    suspend fun getHabitLog(userId: Int, habitId: Int, date: String): HabitLog? =
        habitDao.getHabitLog(userId, habitId, date)
    suspend fun insertHabitLog(habitLog: HabitLog): Long = habitDao.insertHabitLog(habitLog)
    suspend fun deleteHabitLogById(id: Int) = habitDao.deleteHabitLogById(id)

    // --- Biopsych Metric operations ---
    fun getAllMetrics(userId: Int): Flow<List<BiopsychMetric>> = metricDao.getAllMetrics(userId)
    fun getMetricsFromDate(userId: Int, fromDate: String): Flow<List<BiopsychMetric>> =
        metricDao.getMetricsFromDate(userId, fromDate)
    suspend fun getMetricByDate(userId: Int, date: String): BiopsychMetric? =
        metricDao.getMetricByDate(userId, date)
    suspend fun insertMetric(metric: BiopsychMetric): Long = metricDao.insertMetric(metric)

    // --- Goal & Milestone operations ---
    fun getGoals(userId: Int): Flow<List<Goal>> = goalDao.getGoals(userId)
    suspend fun getGoalById(id: Int): Goal? = goalDao.getGoalById(id)
    suspend fun insertGoal(goal: Goal): Long = goalDao.insertGoal(goal)
    suspend fun updateGoal(goal: Goal) {
        goalDao.updateGoal(goal)
        recalculateGoalProgressAndSync(goal.id, goal.userId)
    }
    suspend fun deleteGoal(id: Int) = goalDao.deleteGoalById(id)

    fun getMilestonesForGoal(goalId: Int): Flow<List<GoalMilestone>> = goalDao.getMilestonesForGoal(goalId)
    suspend fun insertMilestone(milestone: GoalMilestone, userId: Int): Long {
        val milestoneIdLong = goalDao.insertMilestone(milestone)
        val milestoneId = milestoneIdLong.toInt()
        recalculateGoalProgressAndSync(milestone.goalId, userId)
        return milestoneIdLong
    }

    suspend fun updateMilestone(milestone: GoalMilestone, userId: Int) {
        goalDao.updateMilestone(milestone)
        recalculateGoalProgressAndSync(milestone.goalId, userId)
    }

    suspend fun deleteMilestone(milestoneId: Int, goalId: Int, userId: Int) {
        val milestone = goalDao.getMilestoneById(milestoneId)
        if (milestone != null) {
            val linkedTask = milestone.taskId?.let { taskDao.getTaskById(it) }
                ?: taskDao.getTaskByMilestoneId(milestoneId)
            if (linkedTask != null) {
                taskDao.deleteTaskById(linkedTask.id)
            }
        }
        goalDao.deleteMilestoneById(milestoneId)
        recalculateGoalProgressAndSync(goalId, userId)
    }

    suspend fun toggleMilestone(milestone: GoalMilestone, completed: Boolean, userId: Int) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val updated = milestone.copy(
            completed = completed,
            completedAt = if (completed) todayStr else null
        )
        goalDao.updateMilestone(updated)
        recalculateGoalProgressAndSync(milestone.goalId, userId)
    }

    suspend fun recalculateGoalProgressAndSync(goalId: Int, userId: Int) {
        val goal = goalDao.getGoalById(goalId) ?: return
        val milestones = goalDao.getMilestonesList(goalId)
        val todayStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())

        if (milestones.isEmpty()) {
            goalDao.updateGoal(goal.copy(progress = 0, status = "ACTIVE"))
            return
        }

        // Auto-complete parent milestones if all their children are completed
        val byParentMap = milestones.groupBy { it.parentId }
        milestones.forEach { m ->
            val children = byParentMap[m.id]
            if (!children.isNullOrEmpty() && children.all { it.completed } && !m.completed) {
                goalDao.updateMilestone(m.copy(completed = true, completedAt = todayStr))
            }
        }

        val refreshedMilestones = goalDao.getMilestonesList(goalId)
        val activeMilestoneIds = computeActiveMilestoneIds(refreshedMilestones)

        refreshedMilestones.forEach { m ->
            val isActive = activeMilestoneIds.contains(m.id)
            val linkedTask = m.taskId?.let { taskDao.getTaskById(it) } ?: taskDao.getTaskByMilestoneId(m.id)

            if (isActive && !m.completed) {
                // Should have an active task in Tasks list
                if (linkedTask == null) {
                    val newTask = Task(
                        userId = userId,
                        title = m.title,
                        description = m.description,
                        status = "TODO",
                        dueDate = m.targetDate,
                        dueTime = m.dueTime,
                        goalId = goal.id,
                        milestoneId = m.id,
                        category = goal.category,
                        createdAt = todayStr
                    )
                    val newTaskId = taskDao.insertTask(newTask).toInt()
                    goalDao.updateMilestone(m.copy(taskId = newTaskId))
                } else {
                    // Sync attributes
                    val updatedTask = linkedTask.copy(
                        title = m.title,
                        description = m.description,
                        dueDate = m.targetDate,
                        dueTime = m.dueTime,
                        category = goal.category,
                        status = if (linkedTask.status == "DONE") "TODO" else linkedTask.status
                    )
                    taskDao.updateTask(updatedTask)
                }
            } else if (!isActive && !m.completed) {
                // Inactive in sequential chain -> remove task if exists
                if (linkedTask != null) {
                    taskDao.deleteTaskById(linkedTask.id)
                    goalDao.updateMilestone(m.copy(taskId = null))
                }
            } else if (m.completed) {
                // Sync completed status to task
                if (linkedTask != null && linkedTask.status != "DONE") {
                    taskDao.updateTask(linkedTask.copy(status = "DONE", completedAt = m.completedAt ?: todayStr))
                }
            }
        }

        val finalMilestones = goalDao.getMilestonesList(goalId)
        val completedCount = finalMilestones.count { it.completed }
        val progress = (completedCount.toFloat() / finalMilestones.size * 100).toInt()
        val newStatus = if (progress == 100) "ACHIEVED" else "ACTIVE"
        goalDao.updateGoal(goal.copy(progress = progress, status = newStatus))
    }

    private fun computeActiveMilestoneIds(allMilestones: List<GoalMilestone>): Set<Int> {
        val activeIds = mutableSetOf<Int>()
        val byParent = allMilestones.groupBy { it.parentId }

        fun processGroup(parentId: Int?) {
            val siblings = byParent[parentId]?.sortedWith(compareBy({ it.orderIndex }, { it.id })) ?: return
            val isSequentialGroup = siblings.any { it.dependencyType == "SEQUENTIAL" }

            if (isSequentialGroup) {
                val firstUncompleted = siblings.firstOrNull { !it.completed }
                siblings.forEach { sib ->
                    if (sib.completed) {
                        activeIds.add(sib.id)
                        processGroup(sib.id)
                    } else if (sib.id == firstUncompleted?.id) {
                        activeIds.add(sib.id)
                        processGroup(sib.id)
                    }
                }
            } else {
                siblings.forEach { sib ->
                    activeIds.add(sib.id)
                    processGroup(sib.id)
                }
            }
        }

        processGroup(null)
        return activeIds
    }

    // --- Task operations ---
    fun getAllTasks(userId: Int): Flow<List<Task>> = taskDao.getAllTasks(userId)
    suspend fun getTaskById(id: Int): Task? = taskDao.getTaskById(id)
    suspend fun insertTask(task: Task): Long = taskDao.insertTask(task)
    suspend fun updateTask(task: Task) {
        taskDao.updateTask(task)
        // Bi-directional state sync with linked GoalMilestone if present
        if (task.milestoneId != null) {
            val milestone = goalDao.getMilestoneById(task.milestoneId)
            if (milestone != null) {
                val isCompleted = task.status == "DONE"
                if (milestone.completed != isCompleted) {
                    val todayStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                    val updatedMilestone = milestone.copy(
                        completed = isCompleted,
                        completedAt = if (isCompleted) todayStr else null
                    )
                    goalDao.updateMilestone(updatedMilestone)
                    recalculateGoalProgressAndSync(milestone.goalId, task.userId)
                }
            }
        }
    }
    suspend fun deleteTask(id: Int) = taskDao.deleteTaskById(id)

    // --- Event operations ---
    fun getAllEvents(userId: Int): Flow<List<ScheduleEvent>> = eventDao.getAllEvents(userId)
    fun getEventsByDate(userId: Int, date: String): Flow<List<ScheduleEvent>> = eventDao.getEventsByDate(userId, date)
    fun getEventsRange(userId: Int, fromDate: String, toDate: String): Flow<List<ScheduleEvent>> = 
        eventDao.getEventsRange(userId, fromDate, toDate)
    suspend fun insertEvent(event: ScheduleEvent): Long = eventDao.insertEvent(event)
    suspend fun deleteEvent(id: Int) = eventDao.deleteEventById(id)

    // --- Journal operations ---
    fun getAllJournals(userId: Int): Flow<List<JournalEntry>> = journalDao.getAllJournals(userId)
    suspend fun getJournalByDate(userId: Int, date: String): JournalEntry? = journalDao.getJournalByDate(userId, date)
    fun getJournalsFromDate(userId: Int, fromDate: String): Flow<List<JournalEntry>> = 
        journalDao.getJournalsFromDate(userId, fromDate)
    suspend fun saveJournal(journal: JournalEntry): Long {
        val existing = journalDao.getJournalByDate(journal.userId, journal.date)
        return if (existing != null) {
            journalDao.updateJournal(journal.copy(id = existing.id))
            existing.id.toLong()
        } else {
            journalDao.insertJournal(journal)
        }
    }

    // --- Energy logs operations ---
    fun getAllEnergyLogs(userId: Int): Flow<List<EnergyLog>> = energyDao.getAllEnergyLogs(userId)
    suspend fun insertEnergyLog(log: EnergyLog): Long = energyDao.insertEnergyLog(log)
}
