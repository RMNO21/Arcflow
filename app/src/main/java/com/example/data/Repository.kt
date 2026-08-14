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
    suspend fun updateUser(user: User) = userDao.updateUser(user)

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

    // --- Habit Day Off operations ---
    fun getAllDayOffs(userId: Int): Flow<List<HabitDayOff>> = habitDao.getAllDayOffs(userId)
    suspend fun getDayOffsForDate(userId: Int, date: String): List<HabitDayOff> = habitDao.getDayOffsForDate(userId, date)
    suspend fun insertDayOff(dayOff: HabitDayOff): Long = habitDao.insertDayOff(dayOff)
    suspend fun deleteDayOffById(id: Int) = habitDao.deleteDayOffById(id)
    suspend fun deleteDayOffsForDate(userId: Int, date: String) = habitDao.deleteDayOffsForDate(userId, date)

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
    suspend fun deleteGoal(id: Int) {
        val milestones = goalDao.getMilestonesList(id)
        val milestoneIds = milestones.map { it.id }
        if (milestoneIds.isNotEmpty()) {
            taskDao.deleteTasksByMilestoneIds(milestoneIds)
        }
        taskDao.deleteTasksByGoalId(id)
        goalDao.deleteMilestonesByGoalId(id)
        goalDao.deleteGoalById(id)
    }

    fun getMilestonesForGoal(goalId: Int): Flow<List<GoalMilestone>> = goalDao.getMilestonesForGoal(goalId)
    suspend fun getMilestonesList(goalId: Int): List<GoalMilestone> = goalDao.getMilestonesList(goalId)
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

    suspend fun updateStepDetails(
        milestone: GoalMilestone,
        title: String,
        description: String?,
        targetDate: String?,
        dueTime: String?,
        userId: Int,
        dependsOnMilestoneId: Int? = milestone.dependsOnMilestoneId,
        status: String = milestone.status
    ) {
        val updated = milestone.copy(
            title = title,
            description = description,
            targetDate = targetDate,
            dueTime = dueTime,
            dependsOnMilestoneId = dependsOnMilestoneId,
            status = status
        )
        goalDao.updateMilestone(updated)
        recalculateGoalProgressAndSync(milestone.goalId, userId)
    }

    suspend fun setMilestoneStatus(
        milestoneId: Int,
        newStatus: String,
        userId: Int
    ) {
        val milestone = goalDao.getMilestoneById(milestoneId) ?: return
        val updated = milestone.copy(status = newStatus)
        goalDao.updateMilestone(updated)
        recalculateGoalProgressAndSync(milestone.goalId, userId)
    }

    suspend fun moveStep(
        milestone: GoalMilestone,
        directionUp: Boolean,
        userId: Int
    ) {
        val allMilestones = goalDao.getMilestonesList(milestone.goalId)
        val siblings = allMilestones.filter { it.parentId == milestone.parentId }
            .sortedWith(compareBy({ it.orderIndex }, { it.id }))

        val currentIndex = siblings.indexOfFirst { it.id == milestone.id }
        if (currentIndex == -1) return

        val targetIndex = if (directionUp) currentIndex - 1 else currentIndex + 1
        if (targetIndex < 0 || targetIndex >= siblings.size) return

        val mutableSiblings = siblings.toMutableList()
        val temp = mutableSiblings[currentIndex]
        mutableSiblings[currentIndex] = mutableSiblings[targetIndex]
        mutableSiblings[targetIndex] = temp

        mutableSiblings.forEachIndexed { idx, item ->
            goalDao.updateMilestone(item.copy(orderIndex = idx))
        }

        recalculateGoalProgressAndSync(milestone.goalId, userId)
    }

    suspend fun deleteMilestone(milestoneId: Int, goalId: Int, userId: Int) {
        val allMilestones = goalDao.getMilestonesList(goalId)
        val targetMilestone = allMilestones.find { it.id == milestoneId }
        val childSteps = allMilestones.filter { it.parentId == milestoneId }
        val idsToDelete = listOf(milestoneId) + childSteps.map { it.id }

        // Clean up linked tasks from Tasks list
        taskDao.deleteTasksByMilestoneIds(idsToDelete)
        taskDao.deleteTasksByMilestoneId(milestoneId)
        targetMilestone?.taskId?.let { taskDao.deleteTaskById(it) }
        childSteps.forEach { step ->
            taskDao.deleteTasksByMilestoneId(step.id)
            step.taskId?.let { taskDao.deleteTaskById(it) }
        }

        // Delete children and the milestone itself
        goalDao.deleteMilestonesByParentId(milestoneId)
        goalDao.deleteMilestoneById(milestoneId)

        recalculateGoalProgressAndSync(goalId, userId)
    }

    suspend fun toggleMilestone(milestone: GoalMilestone, completed: Boolean, userId: Int) {
        val todayStr = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
        val updated = milestone.copy(
            completed = completed,
            completedAt = if (completed) todayStr else null,
            status = if (completed) "COMPLETED" else "IN_PROGRESS"
        )
        goalDao.updateMilestone(updated)

        // If toggling a parent milestone, toggle all child steps to match
        if (milestone.parentId == null) {
            val children = goalDao.getMilestonesList(milestone.goalId).filter { it.parentId == milestone.id }
            children.forEach { child ->
                goalDao.updateMilestone(
                    child.copy(
                        completed = completed,
                        completedAt = if (completed) todayStr else null,
                        status = if (completed) "COMPLETED" else "IN_PROGRESS"
                    )
                )
            }
        }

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
                goalDao.updateMilestone(m.copy(completed = true, completedAt = todayStr, status = "COMPLETED"))
            } else if (!children.isNullOrEmpty() && children.any { !it.completed } && m.completed) {
                goalDao.updateMilestone(m.copy(completed = false, completedAt = null, status = "IN_PROGRESS"))
            }
        }

        // Auto-start dependent milestones whose prerequisite is now completed
        val midMilestones = goalDao.getMilestonesList(goalId)
        val midMilestoneById = midMilestones.associateBy { it.id }
        val rootList = midMilestones.filter { it.parentId == null }
        rootList.forEach { m ->
            if (m.status == "NOT_STARTED" && m.dependsOnMilestoneId != null) {
                val prereq = midMilestoneById[m.dependsOnMilestoneId]
                if (prereq != null && prereq.completed) {
                    goalDao.updateMilestone(m.copy(status = "IN_PROGRESS"))
                }
            }
        }

        val refreshedMilestones = goalDao.getMilestonesList(goalId)
        val activeMilestoneIds = computeActiveMilestoneIds(refreshedMilestones)
        val byParentMapRefreshed = refreshedMilestones.groupBy { it.parentId }

        refreshedMilestones.forEach { m ->
            val isStep = m.parentId != null
            val hasChildren = !byParentMapRefreshed[m.id].isNullOrEmpty()
            val isActiveStep = isStep && activeMilestoneIds.contains(m.id) && !hasChildren
            val linkedTask = m.taskId?.let { taskDao.getTaskById(it) } ?: taskDao.getTaskByMilestoneId(m.id)

            if (isStep && isActiveStep && !m.completed) {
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
            } else if ((!isStep || !isActiveStep) && !m.completed) {
                // Inactive step or paused / not started milestone -> remove task if exists
                if (linkedTask != null) {
                    taskDao.deleteTaskById(linkedTask.id)
                    goalDao.updateMilestone(m.copy(taskId = null))
                }
            } else if (m.completed) {
                if (isStep) {
                    // Sync completed status to task
                    if (linkedTask != null && linkedTask.status != "DONE") {
                        taskDao.updateTask(linkedTask.copy(status = "DONE", completedAt = m.completedAt ?: todayStr))
                    }
                } else {
                    // Root milestone completed -> remove task if any existed
                    if (linkedTask != null) {
                        taskDao.deleteTaskById(linkedTask.id)
                        goalDao.updateMilestone(m.copy(taskId = null))
                    }
                }
            }
        }

        val finalMilestones = goalDao.getMilestonesList(goalId)
        val leaves = finalMilestones.filter { m -> finalMilestones.none { it.parentId == m.id } }
        val completedLeaves = leaves.count { it.completed }
        val progress = if (leaves.isNotEmpty()) {
            (completedLeaves.toFloat() / leaves.size * 100).toInt()
        } else {
            (finalMilestones.count { it.completed }.toFloat() / finalMilestones.size * 100).toInt()
        }
        val newStatus = if (progress == 100) "ACHIEVED" else "ACTIVE"
        goalDao.updateGoal(goal.copy(progress = progress, status = newStatus))
    }

    suspend fun syncAllGoals(userId: Int) {
        val goals = goalDao.getGoalsList(userId)
        goals.forEach { goal ->
            recalculateGoalProgressAndSync(goal.id, userId)
        }
    }

    private fun computeActiveMilestoneIds(allMilestones: List<GoalMilestone>): Set<Int> {
        val activeIds = mutableSetOf<Int>()
        val byParent = allMilestones.groupBy { it.parentId }
        val milestoneById = allMilestones.associateBy { it.id }

        // 1. Inter-Milestone (Parallel or Sequential Prerequisites):
        val rootMilestones = byParent[null]?.sortedWith(compareBy({ it.orderIndex }, { it.id })) ?: emptyList()

        for (milestone in rootMilestones) {
            val isPrereqMet = milestone.dependsOnMilestoneId == null ||
                    milestoneById[milestone.dependsOnMilestoneId]?.completed == true

            val isRootActive = (milestone.status == "IN_PROGRESS" && isPrereqMet) ||
                    (milestone.status != "PAUSED" && milestone.status != "NOT_STARTED" && isPrereqMet)

            if (isRootActive || milestone.completed) {
                activeIds.add(milestone.id)

                if (isRootActive && !milestone.completed) {
                    // 2. Intra-Milestone (Strict Sequential Chain):
                    // Steps inside an active Milestone form a linear chain (Step_n -> Step_{n+1}).
                    val steps = byParent[milestone.id]?.sortedWith(compareBy({ it.orderIndex }, { it.id })) ?: emptyList()
                    var prevCompleted = true
                    for (step in steps) {
                        if (prevCompleted) {
                            activeIds.add(step.id)
                        }
                        if (!step.completed) {
                            prevCompleted = false
                        }
                    }
                }
            }
        }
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
    suspend fun deleteTask(id: Int) {
        val task = taskDao.getTaskById(id)
        if (task?.milestoneId != null) {
            val milestone = goalDao.getMilestoneById(task.milestoneId)
            if (milestone?.taskId == id) {
                goalDao.updateMilestone(milestone.copy(taskId = null))
            }
        }
        taskDao.deleteTaskById(id)
    }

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
