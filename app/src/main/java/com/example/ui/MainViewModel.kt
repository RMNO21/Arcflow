package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import retrofit2.HttpException
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.roundToInt

enum class AppTab {
    OVERVIEW, HABITS, TASKS, GOALS, SCHEDULE, JOURNAL, ANALYTICS
}

data class TaskTimerState(
    val taskId: Int,
    val isRunning: Boolean = false,
    val startSystemTimeMs: Long = 0L,
    val accumulatedSeconds: Long = 0L,
    val setDurationEnabled: Boolean = false,
    val targetSeconds: Long = 0L
)

sealed class AiAnalysisState {
    object Idle : AiAnalysisState()
    object Loading : AiAnalysisState()
    data class Success(val insight: String) : AiAnalysisState()
    data class Error(val message: String) : AiAnalysisState()
}

sealed class AiPlanState {
    object Idle : AiPlanState()
    object Loading : AiPlanState()
    data class Success(val goalTitle: String, val milestoneCount: Int, val stepCount: Int) : AiPlanState()
    data class Error(val message: String) : AiPlanState()
}

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: AppRepository

    // Current Session / Active User State
    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    // Navigation state
    private val _activeTab = MutableStateFlow(AppTab.OVERVIEW)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    // UI Toast Feedback state
    private val _toastMessage = MutableStateFlow<String?>(null)
    val toastMessage: StateFlow<String?> = _toastMessage.asStateFlow()

    // Task Timers State Map (taskId -> TaskTimerState)
    private val _taskTimers = MutableStateFlow<Map<Int, TaskTimerState>>(emptyMap())
    val taskTimers: StateFlow<Map<Int, TaskTimerState>> = _taskTimers.asStateFlow()

    // AI Analysis State
    private val _aiAnalysisState = MutableStateFlow<AiAnalysisState>(AiAnalysisState.Idle)
    val aiAnalysisState: StateFlow<AiAnalysisState> = _aiAnalysisState.asStateFlow()

    // AI Goal Planning State
    private val _aiGoalPlanState = MutableStateFlow<AiPlanState>(AiPlanState.Idle)
    val aiGoalPlanState: StateFlow<AiPlanState> = _aiGoalPlanState.asStateFlow()

    fun clearAiGoalPlanState() {
        _aiGoalPlanState.value = AiPlanState.Idle
    }

    // User Custom Gemini API Key & Language State
    private val prefs = application.getSharedPreferences("copilot_prefs", android.content.Context.MODE_PRIVATE)
    private val _userGeminiApiKey = MutableStateFlow(prefs.getString("gemini_api_key", "") ?: "")
    val userGeminiApiKey: StateFlow<String> = _userGeminiApiKey.asStateFlow()

    private val _userAiLanguage = MutableStateFlow(prefs.getString("ai_language", "English") ?: "English")
    val userAiLanguage: StateFlow<String> = _userAiLanguage.asStateFlow()

    private val _userAiMode = MutableStateFlow(prefs.getString("ai_mode", "Detailed") ?: "Detailed")
    val userAiMode: StateFlow<String> = _userAiMode.asStateFlow()

    val defaultCategories = listOf("Health", "Mind", "Work", "Social", "Finance", "Other")

    private fun loadCategoriesFromPrefs(): List<String> {
        val saved = prefs.getString("user_categories", null)
        val list = if (saved.isNullOrBlank()) {
            defaultCategories.toList()
        } else {
            saved.split("|||").map { it.trim() }.filter { it.isNotBlank() }
        }
        val finalList = if (list.isEmpty()) defaultCategories.toList() else list
        return if (finalList.none { it.equals("Other", ignoreCase = true) }) {
            finalList + "Other"
        } else {
            finalList
        }
    }

    private val _userCategories = MutableStateFlow(loadCategoriesFromPrefs())
    val userCategories: StateFlow<List<String>> = _userCategories.asStateFlow()

    fun addCategory(category: String) {
        val trimmed = category.trim()
        if (trimmed.isBlank()) return
        val current = _userCategories.value.toMutableList()
        if (current.any { it.equals(trimmed, ignoreCase = true) }) {
            showToast("Category \"$trimmed\" already exists")
            return
        }
        current.add(trimmed)
        saveCategories(current)
        showToast("Category \"$trimmed\" added")
    }

    fun removeCategory(category: String) {
        if (category.equals("Other", ignoreCase = true) || category.equals("Others", ignoreCase = true)) {
            showToast("Default category cannot be deleted")
            return
        }
        val current = _userCategories.value.toMutableList()
        if (current.size <= 1) {
            showToast("At least one category is required")
            return
        }
        val removed = current.removeAll { it.equals(category, ignoreCase = true) }
        if (removed) {
            saveCategories(current)
            showToast("Category \"$category\" removed")
        }
    }

    fun renameCategory(oldName: String, newName: String) {
        if (oldName.equals("Other", ignoreCase = true)) {
            showToast("Default category \"Other\" cannot be renamed")
            return
        }
        val trimmed = newName.trim()
        if (trimmed.isBlank()) return
        val current = _userCategories.value.toMutableList()
        val index = current.indexOfFirst { it.equals(oldName, ignoreCase = true) }
        if (index != -1) {
            current[index] = trimmed
            saveCategories(current)
            showToast("Category renamed to \"$trimmed\"")
        }
    }

    fun resetCategories() {
        saveCategories(defaultCategories)
        showToast("Categories reset to defaults")
    }

    private fun saveCategories(list: List<String>) {
        val joined = list.joinToString("|||")
        prefs.edit().putString("user_categories", joined).apply()
        _userCategories.value = list
    }

    fun saveGeminiApiKey(key: String) {
        val trimmed = key.trim()
        prefs.edit().putString("gemini_api_key", trimmed).apply()
        _userGeminiApiKey.value = trimmed
        showToast(if (trimmed.isNotBlank()) "Gemini API Key saved!" else "Gemini API Key cleared.")
    }

    fun saveAiLanguage(lang: String) {
        prefs.edit().putString("ai_language", lang).apply()
        _userAiLanguage.value = lang
        showToast("AI Output Language set to $lang")
    }

    fun saveAiMode(mode: String) {
        prefs.edit().putString("ai_mode", mode).apply()
        _userAiMode.value = mode
        showToast("AI Output Format set to $mode")
    }

    init {
        val database = AppDatabase.getDatabase(application)
        repository = AppRepository(database)
        
        // Auto-login a default user for friction-free local experience
        viewModelScope.launch {
            val defaultUsername = "arcflow_user"
            var user = repository.getUserByUsername(defaultUsername)
            if (user == null) {
                // Check if previous user exists to migrate or create new
                val oldUser = repository.getUserByUsername("copilot_user")
                if (oldUser != null) {
                    val updated = oldUser.copy(displayName = "Arcflow")
                    repository.updateUser(updated)
                    user = updated
                } else {
                    val todayStr = getTodayISO()
                    val newUser = User(
                        username = defaultUsername,
                        passwordHash = "local_bypass",
                        displayName = "Arcflow",
                        createdAt = todayStr
                    )
                    val newId = repository.registerUser(newUser)
                    user = newUser.copy(id = newId.toInt())
                }
            } else if (user.displayName == "Co-Pilot Pro") {
                val updated = user.copy(displayName = "Arcflow")
                repository.updateUser(updated)
                user = updated
            }
            _currentUser.value = user
            user?.let { repository.syncAllGoals(it.id) }
        }
    }

    // Trigger feedback toast
    fun showToast(message: String) {
        _toastMessage.value = message
        viewModelScope.launch {
            kotlinx.coroutines.delay(3000)
            if (_toastMessage.value == message) {
                _toastMessage.value = null
            }
        }
    }

    fun clearToast() {
        _toastMessage.value = null
    }

    fun setTab(tab: AppTab) {
        _activeTab.value = tab
    }

    // Reactive Flows bound to current user
    val habits: Flow<List<Habit>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getActiveHabits(user.id)
    }

    val allHabitsIncludingArchived: Flow<List<Habit>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllHabits(user.id)
    }

    val habitLogs: Flow<List<HabitLog>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllHabitLogs(user.id)
    }

    val metrics: Flow<List<BiopsychMetric>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllMetrics(user.id)
    }

    val goals: Flow<List<Goal>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getGoals(user.id)
    }

    val tasks: Flow<List<Task>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllTasks(user.id)
    }

    val events: Flow<List<ScheduleEvent>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllEvents(user.id)
    }

    val journals: Flow<List<JournalEntry>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllJournals(user.id)
    }

    val energyLogs: Flow<List<EnergyLog>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllEnergyLogs(user.id)
    }

    val dayOffs: Flow<List<HabitDayOff>> = currentUser.flatMapLatest { user ->
        if (user == null) flowOf(emptyList())
        else repository.getAllDayOffs(user.id)
    }

    // Streaks calculation derived from habits, logs & excused day offs
    val streaks: Flow<List<StreakInfo>> = combine(habits, habitLogs, dayOffs) { habitList, logsList, dayOffList ->
        habitList.map { habit ->
            calculateStreak(habit, logsList.filter { it.habitId == habit.id }, dayOffList)
        }
    }

    // --- Authentication Actions ---
    fun registerCustomUser(username: String, displayName: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            if (username.isBlank() || displayName.isBlank()) {
                showToast("Fields cannot be empty")
                return@launch
            }
            val existing = repository.getUserByUsername(username)
            if (existing != null) {
                showToast("Username already exists")
                return@launch
            }
            val todayStr = getTodayISO()
            val newUser = User(
                username = username,
                passwordHash = "user_configured",
                displayName = displayName,
                createdAt = todayStr
            )
            val newId = repository.registerUser(newUser)
            _currentUser.value = newUser.copy(id = newId.toInt())
            showToast("Successfully registered!")
            onSuccess()
        }
    }

    fun loginCustomUser(username: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            val user = repository.getUserByUsername(username)
            if (user != null) {
                _currentUser.value = user
                showToast("Logged in as ${user.displayName}")
                onSuccess()
            } else {
                showToast("User not found")
            }
        }
    }

    fun logout() {
        _currentUser.value = null
        showToast("Logged out")
    }

    // --- Habits Actions ---
    fun addHabit(
        name: String,
        description: String?,
        category: String = "OTHER",
        duration: Int = 30
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            if (name.isBlank()) {
                showToast("Habit name is required")
                return@launch
            }
            val newHabit = Habit(
                userId = user.id,
                name = name,
                description = description,
                category = if (category.isBlank()) "OTHER" else category,
                isTimeBased = true,
                targetDuration = duration,
                baselineDuration = maxOf(5, duration / 3),
                color = "#d0bcff",
                createdAt = getTodayISO()
            )
            repository.insertHabit(newHabit)
            showToast("Habit '$name' created!")
        }
    }

    fun updateHabit(habit: Habit) {
        viewModelScope.launch {
            repository.updateHabit(habit)
            showToast("Habit updated")
        }
    }

    fun deleteHabit(habitId: Int) {
        viewModelScope.launch {
            repository.deleteHabit(habitId)
            showToast("Habit archived")
        }
    }

    fun toggleHabitToday(habit: Habit) {
        val user = currentUser.value ?: return
        val today = getTodayISO()
        viewModelScope.launch {
            val existingLog = repository.getHabitLog(user.id, habit.id, today)
            if (existingLog != null) {
                repository.deleteHabitLogById(existingLog.id)
                showToast("Unchecked ${habit.name}")
            } else {
                val newLog = HabitLog(
                    userId = user.id,
                    habitId = habit.id,
                    date = today,
                    duration = habit.targetDuration,
                    status = "FULL",
                    notes = null,
                    createdAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                )
                repository.insertHabitLog(newLog)
                showToast("Logged ${habit.name}")
            }
        }
    }

    // --- Log Actions ---
    fun logHabit(habitId: Int, duration: Int, date: String, notes: String?) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val habit = repository.getHabitById(habitId) ?: return@launch
            
            // Calculate status based on duration and targets
            val status = when {
                duration >= habit.targetDuration -> "FULL"
                duration >= habit.baselineDuration -> "MINIMUM"
                else -> "FORGIVEN"
            }

            val newLog = HabitLog(
                userId = user.id,
                habitId = habitId,
                date = date,
                duration = duration,
                status = status,
                notes = notes,
                createdAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
            )
            repository.insertHabitLog(newLog)
            showToast("Logged $duration mins for ${habit.name} (${status})")
        }
    }

    fun deleteLog(logId: Int) {
        viewModelScope.launch {
            repository.deleteHabitLogById(logId)
            showToast("Log deleted")
        }
    }

    // --- Habit Day Off Actions ---
    fun setDayOff(date: String, excuse: String, habitId: Int? = null) {
        val user = currentUser.value ?: return
        if (excuse.isBlank()) {
            showToast("Please provide a reason or excuse for the day off")
            return
        }
        viewModelScope.launch {
            val dayOff = HabitDayOff(
                userId = user.id,
                habitId = habitId,
                date = date,
                excuse = excuse.trim(),
                createdAt = getTodayISO()
            )
            repository.insertDayOff(dayOff)
            showToast("🌴 Day off set for $date")
        }
    }

    fun deleteDayOff(dayOffId: Int) {
        viewModelScope.launch {
            repository.deleteDayOffById(dayOffId)
            showToast("Day off removed")
        }
    }

    fun deleteDayOffForDate(date: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.deleteDayOffsForDate(user.id, date)
            showToast("Day off removed for $date")
        }
    }

    // --- Metric Actions ---
    fun saveMetric(chronotype: Int, sleepQuality: Int, sleepHours: Double, fatigue: Int, notes: String?, date: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val newMetric = BiopsychMetric(
                userId = user.id,
                date = date,
                chronotypeScore = chronotype,
                sleepQuality = sleepQuality,
                sleepHours = sleepHours,
                postTaskFatigue = fatigue,
                notes = notes,
                createdAt = getTodayISO()
            )
            repository.insertMetric(newMetric)
            showToast("Daily wellness metric recorded!")
        }
    }

    // --- Goal Actions ---
    fun addGoal(title: String, description: String?, type: String, category: String = "Others", targetDate: String?, color: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            if (title.isBlank()) {
                showToast("Goal title is required")
                return@launch
            }
            val newGoal = Goal(
                userId = user.id,
                title = title,
                description = description,
                type = type,
                category = if (category.isBlank()) "Others" else category,
                targetDate = targetDate,
                color = color,
                createdAt = getTodayISO()
            )
            repository.insertGoal(newGoal)
            showToast("Goal '$title' created!")
        }
    }

    fun updateGoal(goal: Goal) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.updateGoal(goal)
            showToast("Goal updated")
        }
    }

    fun editGoal(
        goalId: Int,
        title: String,
        description: String?,
        category: String,
        targetDate: String?
    ) {
        val user = currentUser.value ?: return
        if (title.isBlank()) {
            showToast("Goal title is required")
            return
        }
        viewModelScope.launch {
            val existing = repository.getGoalById(goalId) ?: return@launch
            val updated = existing.copy(
                title = title.trim(),
                description = description?.takeIf { it.isNotBlank() },
                category = if (category.isBlank()) "Others" else category,
                targetDate = targetDate?.takeIf { it.isNotBlank() }
            )
            repository.updateGoal(updated)
            showToast("Goal '${updated.title}' updated")
        }
    }

    fun deleteGoal(goalId: Int) {
        viewModelScope.launch {
            repository.deleteGoal(goalId)
            showToast("Goal deleted")
        }
    }

    fun getMilestonesForGoal(goalId: Int): Flow<List<GoalMilestone>> = repository.getMilestonesForGoal(goalId)

    fun addMilestone(
        goalId: Int,
        title: String,
        description: String?,
        parentId: Int? = null,
        dependsOnMilestoneId: Int? = null,
        status: String = if (dependsOnMilestoneId != null) "NOT_STARTED" else "IN_PROGRESS",
        dependencyType: String = "SEQUENTIAL",
        targetDate: String? = null,
        dueTime: String? = null,
        orderIndex: Int = 0
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            if (title.isBlank()) {
                showToast("Milestone title is required")
                return@launch
            }
            val milestone = GoalMilestone(
                goalId = goalId,
                parentId = parentId,
                dependsOnMilestoneId = dependsOnMilestoneId,
                title = title.trim(),
                description = description?.takeIf { it.isNotBlank() },
                targetDate = targetDate,
                dueTime = dueTime,
                completed = false,
                status = status,
                completedAt = null,
                dependencyType = "SEQUENTIAL",
                orderIndex = orderIndex,
                createdAt = getTodayISO()
            )
            repository.insertMilestone(milestone, user.id)
            showToast("Milestone added")
        }
    }

    fun addStepByStepMilestones(
        goalId: Int,
        parentId: Int?,
        steps: List<Pair<String, String?>>,
        dependsOnMilestoneId: Int? = null,
        targetDate: String? = null,
        dueTime: String? = null
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val validSteps = steps.filter { it.first.isNotBlank() }
            if (validSteps.isEmpty()) {
                showToast("At least one step title is required")
                return@launch
            }

            val existing = repository.getMilestonesList(goalId)
            val siblingCount = existing.count { it.parentId == parentId }

            // If creating root milestones and dependsOnMilestoneId is set:
            val initialStatus = if (parentId == null && dependsOnMilestoneId != null) "NOT_STARTED" else "IN_PROGRESS"

            validSteps.forEachIndexed { idx, step ->
                val milestone = GoalMilestone(
                    goalId = goalId,
                    parentId = parentId,
                    dependsOnMilestoneId = if (parentId == null) dependsOnMilestoneId else null,
                    title = step.first.trim(),
                    description = step.second?.takeIf { it.isNotBlank() },
                    targetDate = targetDate,
                    dueTime = dueTime,
                    completed = false,
                    status = initialStatus,
                    completedAt = null,
                    dependencyType = "SEQUENTIAL",
                    orderIndex = siblingCount + idx,
                    createdAt = getTodayISO()
                )
                repository.insertMilestone(milestone, user.id)
            }
            showToast("Added ${validSteps.size} item(s)")
        }
    }

    fun updateStepDetails(
        milestone: GoalMilestone,
        title: String,
        description: String?,
        targetDate: String?,
        dueTime: String?,
        dependsOnMilestoneId: Int? = milestone.dependsOnMilestoneId,
        status: String = milestone.status
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.updateStepDetails(
                milestone = milestone,
                title = title.trim(),
                description = description?.takeIf { it.isNotBlank() },
                targetDate = targetDate,
                dueTime = dueTime,
                userId = user.id,
                dependsOnMilestoneId = dependsOnMilestoneId,
                status = status
            )
            showToast("Updated successfully")
        }
    }

    fun setMilestoneStatus(milestone: GoalMilestone, newStatus: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.setMilestoneStatus(milestone.id, newStatus, user.id)
            val toastText = when (newStatus) {
                "IN_PROGRESS" -> "▶ Milestone started / active"
                "PAUSED" -> "⏸ Milestone paused (steps hidden from Tasks)"
                "NOT_STARTED" -> "⏳ Milestone set to not started"
                "COMPLETED" -> "✓ Milestone completed"
                else -> "Milestone status updated"
            }
            showToast(toastText)
        }
    }

    fun startMilestone(milestone: GoalMilestone) {
        setMilestoneStatus(milestone, "IN_PROGRESS")
    }

    fun pauseMilestone(milestone: GoalMilestone) {
        setMilestoneStatus(milestone, "PAUSED")
    }

    fun resumeMilestone(milestone: GoalMilestone) {
        setMilestoneStatus(milestone, "IN_PROGRESS")
    }

    fun moveStepUp(milestone: GoalMilestone) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.moveStep(milestone, directionUp = true, userId = user.id)
        }
    }

    fun moveStepDown(milestone: GoalMilestone) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.moveStep(milestone, directionUp = false, userId = user.id)
        }
    }

    fun toggleMilestone(milestone: GoalMilestone, completed: Boolean) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.toggleMilestone(milestone, completed, user.id)
            showToast(if (completed) "Milestone completed!" else "Milestone unchecked")
        }
    }

    fun deleteMilestone(milestoneId: Int, goalId: Int) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.deleteMilestone(milestoneId, goalId, user.id)
            showToast("Milestone deleted")
        }
    }

    // --- Task Actions ---
    fun addTask(
        title: String,
        description: String?,
        priority: String = "MEDIUM",
        category: String = "Others",
        goalId: Int? = null,
        habitId: Int? = null,
        dueDate: String? = null,
        dueTime: String? = null,
        repeatType: String? = null,
        repeatDayOfWeek: String? = null,
        setDurationEnabled: Boolean = false,
        estimatedMinutes: Int? = null
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            if (title.isBlank()) {
                showToast("Task title is required")
                return@launch
            }
            val newTask = Task(
                userId = user.id,
                title = title,
                description = description,
                priority = priority,
                dueDate = dueDate,
                dueTime = dueTime,
                repeatType = repeatType,
                repeatDayOfWeek = repeatDayOfWeek,
                setDurationEnabled = setDurationEnabled,
                estimatedMinutes = estimatedMinutes,
                goalId = goalId,
                habitId = habitId,
                category = if (category.isBlank()) "Others" else category,
                createdAt = getTodayISO(),
                completedAt = null
            )
            repository.insertTask(newTask)
            showToast("Task created")
        }
    }

    fun updateTaskStatus(task: Task, newStatus: String) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val completedAt = if (newStatus == "DONE") getTodayISO() else null
            repository.updateTask(task.copy(status = newStatus, completedAt = completedAt))

            // Handle recurring task reschedule/auto-generation
            if (newStatus == "DONE" && !task.repeatType.isNullOrBlank() && task.repeatType != "NONE") {
                val nextDueDate = DeadlineUtils.computeNextRecurringDate(
                    currentDueDate = task.dueDate,
                    repeatType = task.repeatType,
                    repeatDayOfWeek = task.repeatDayOfWeek
                )
                val nextRecurringTask = task.copy(
                    id = 0,
                    status = "TODO",
                    dueDate = nextDueDate,
                    completedAt = null,
                    createdAt = getTodayISO()
                )
                repository.insertTask(nextRecurringTask)
            }

            // Auto check off linked habit when checking off an assigned task
            if (newStatus == "DONE" && task.habitId != null) {
                val habit = repository.getHabitById(task.habitId)
                if (habit != null) {
                    val today = getTodayISO()
                    val existingLog = repository.getHabitLog(user.id, habit.id, today)
                    if (existingLog == null) {
                        val habitDuration = task.estimatedMinutes ?: habit.targetDuration
                        val newLog = HabitLog(
                            userId = user.id,
                            habitId = habit.id,
                            date = today,
                            duration = habitDuration,
                            status = "FULL",
                            notes = "Auto-checked via task: ${task.title}",
                            createdAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                        )
                        repository.insertHabitLog(newLog)
                        showToast("Task completed & linked Habit '${habit.name}' checked!")
                        return@launch
                    }
                }
            }
            showToast("Task marked as $newStatus")
        }
    }

    fun updateTask(task: Task) {
        viewModelScope.launch {
            repository.updateTask(task)
            showToast("Task updated")
        }
    }

    fun deleteTask(taskId: Int) {
        viewModelScope.launch {
            repository.deleteTask(taskId)
            showToast("Task deleted")
        }
    }

    // Task Timers Logic
    fun startTaskTimer(taskId: Int, setDurationEnabled: Boolean, targetMinutes: Int?) {
        val targetSecs = (targetMinutes ?: 0) * 60L
        val currentMap = _taskTimers.value.toMutableMap()
        val existing = currentMap[taskId] ?: TaskTimerState(
            taskId = taskId,
            setDurationEnabled = setDurationEnabled,
            targetSeconds = targetSecs
        )
        currentMap[taskId] = existing.copy(
            isRunning = true,
            startSystemTimeMs = System.currentTimeMillis()
        )
        _taskTimers.value = currentMap

        viewModelScope.launch {
            val task = repository.getTaskById(taskId)
            if (task != null && task.status == "TODO") {
                repository.updateTask(task.copy(status = "IN_PROGRESS"))
            }
        }
    }

    fun pauseTaskTimer(taskId: Int) {
        val currentMap = _taskTimers.value.toMutableMap()
        val timer = currentMap[taskId] ?: return
        if (timer.isRunning) {
            val elapsedThisSession = (System.currentTimeMillis() - timer.startSystemTimeMs) / 1000
            currentMap[taskId] = timer.copy(
                isRunning = false,
                accumulatedSeconds = timer.accumulatedSeconds + elapsedThisSession
            )
            _taskTimers.value = currentMap
        }
    }

    fun completeTaskWithTimer(taskId: Int) {
        val user = currentUser.value ?: return
        val currentMap = _taskTimers.value.toMutableMap()
        val timer = currentMap[taskId]
        var totalSecs = timer?.accumulatedSeconds ?: 0L
        if (timer?.isRunning == true) {
            totalSecs += (System.currentTimeMillis() - timer.startSystemTimeMs) / 1000
        }
        val actualMins = maxOf(1, (totalSecs / 60).toInt())
        
        currentMap.remove(taskId)
        _taskTimers.value = currentMap

        viewModelScope.launch {
            val task = repository.getTaskById(taskId)
            if (task != null) {
                val updated = task.copy(
                    status = "DONE",
                    actualMinutes = actualMins,
                    completedAt = getTodayISO()
                )
                repository.updateTask(updated)

                if (task.habitId != null) {
                    val habit = repository.getHabitById(task.habitId)
                    if (habit != null) {
                        val today = getTodayISO()
                        val existingLog = repository.getHabitLog(user.id, habit.id, today)
                        if (existingLog == null) {
                            val habitDuration = task.estimatedMinutes ?: actualMins
                            val newLog = HabitLog(
                                userId = user.id,
                                habitId = habit.id,
                                date = today,
                                duration = habitDuration,
                                status = "FULL",
                                notes = "Auto-checked via timer task: ${task.title}",
                                createdAt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date())
                            )
                            repository.insertHabitLog(newLog)
                            showToast("Task completed & linked Habit '${habit.name}' checked!")
                            return@launch
                        }
                    }
                }
                showToast("Task completed (${actualMins}m logged)")
            }
        }
    }

    fun cancelTaskTimer(taskId: Int) {
        val currentMap = _taskTimers.value.toMutableMap()
        currentMap.remove(taskId)
        _taskTimers.value = currentMap

        viewModelScope.launch {
            val task = repository.getTaskById(taskId)
            if (task != null && task.status == "IN_PROGRESS") {
                repository.updateTask(task.copy(status = "TODO"))
            }
        }
    }

    // --- Event Actions ---
    fun addEvent(
        title: String,
        description: String?,
        date: String,
        startTime: String,
        endTime: String,
        type: String,
        habitId: Int?,
        taskId: Int?,
        color: String?
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            if (title.isBlank() || startTime.isBlank() || endTime.isBlank()) {
                showToast("Title, start time, and end time are required")
                return@launch
            }
            val event = ScheduleEvent(
                userId = user.id,
                title = title,
                description = description,
                date = date,
                startTime = startTime,
                endTime = endTime,
                type = type,
                habitId = habitId,
                taskId = taskId,
                color = color ?: "#d0bcff",
                createdAt = getTodayISO()
            )
            repository.insertEvent(event)
            showToast("Event scheduled successfully")
        }
    }

    fun deleteEvent(eventId: Int) {
        viewModelScope.launch {
            repository.deleteEvent(eventId)
            showToast("Event removed")
        }
    }

    // --- Journal / Reflections Actions ---
    fun saveJournalEntry(
        date: String,
        energy: Int?,
        energyNote: String?,
        mood: Int?,
        moodNote: String?,
        productivity: Int?,
        productivityNote: String?,
        sleepQuality: Int?,
        sleepStartTime: String?,
        sleepEndTime: String?,
        reflections: String?,
        gratitude: String? = null,
        worries: String? = null
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val entry = JournalEntry(
                userId = user.id,
                date = date,
                energy = energy,
                energyNote = energyNote,
                mood = mood,
                moodNote = moodNote,
                productivity = productivity,
                productivityNote = productivityNote,
                sleepQuality = sleepQuality,
                sleepStartTime = sleepStartTime,
                sleepEndTime = sleepEndTime,
                reflections = reflections,
                gratitude = gratitude,
                worries = worries,
                createdAt = getTodayISO()
            )
            repository.saveJournal(entry)
            showToast("Reflection Saved for $date")
        }
    }

    // --- Gemini AI Analytics Engine ---
    fun analyzeDataWithAI() {
        viewModelScope.launch {
            _aiAnalysisState.value = AiAnalysisState.Loading
            try {
                val user = currentUser.value
                if (user == null) {
                    _aiAnalysisState.value = AiAnalysisState.Error("Check network connection")
                    return@launch
                }

                val cal30 = Calendar.getInstance()
                cal30.add(Calendar.DAY_OF_YEAR, -30)
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val from30DateStr = sdf.format(cal30.time)

                val cal7 = Calendar.getInstance()
                cal7.add(Calendar.DAY_OF_YEAR, -7)
                val from7DateStr = sdf.format(cal7.time)

                val goalsList = repository.getGoals(user.id).firstOrNull() ?: emptyList()
                val habitsList = repository.getAllHabits(user.id).firstOrNull() ?: emptyList()
                val tasksList = repository.getAllTasks(user.id).firstOrNull() ?: emptyList()
                val habitLogsList = repository.getHabitLogsFromDate(user.id, from30DateStr).firstOrNull() ?: emptyList()
                val journalsList = repository.getJournalsFromDate(user.id, from30DateStr).firstOrNull() ?: emptyList()

                // Calculate User Activity Tenure
                val allDates = mutableListOf<String>()
                tasksList.forEach { t ->
                    t.createdAt?.let { if (it.length >= 10) allDates.add(it.take(10)) }
                    t.completedAt?.let { if (it.length >= 10) allDates.add(it.take(10)) }
                }
                journalsList.forEach { j -> if (j.date.length >= 10) allDates.add(j.date.take(10)) }
                habitLogsList.forEach { h -> if (h.date.length >= 10) allDates.add(h.date.take(10)) }

                val earliestDateStr = allDates.minOrNull() ?: getTodayISO()
                val earliestDate = try { sdf.parse(earliestDateStr) } catch (e: Exception) { Date() }
                val todayDate = Date()
                val diffDays = maxOf(1, (((todayDate.time - (earliestDate?.time ?: todayDate.time)) / (1000 * 60 * 60 * 24)) + 1).toInt())

                // 7-day Breakdown
                val last7TasksDone = tasksList.filter { it.status == "DONE" && (it.completedAt ?: "") >= from7DateStr }
                val last7TasksPending = tasksList.filter { it.status != "DONE" }
                val last7HabitLogs = habitLogsList.filter { it.date >= from7DateStr }
                val last7Journals = journalsList.filter { it.date >= from7DateStr }.sortedBy { it.date }

                // 30-day Macro
                val last30TasksDone = tasksList.filter { it.status == "DONE" && (it.completedAt ?: "") >= from30DateStr }
                val avgEnergy30 = journalsList.mapNotNull { it.energy }.let { if (it.isNotEmpty()) it.average().roundToInt().toString() else "N/A" }
                val avgMood30 = journalsList.mapNotNull { it.mood }.let { if (it.isNotEmpty()) it.average().roundToInt().toString() else "N/A" }
                val avgProd30 = journalsList.mapNotNull { it.productivity }.let { if (it.isNotEmpty()) it.average().roundToInt().toString() else "N/A" }
                val avgSleep30 = journalsList.mapNotNull { it.sleepQuality }.let { if (it.isNotEmpty()) it.average().roundToInt().toString() else "N/A" }

                val selectedLanguage = _userAiLanguage.value
                val selectedMode = _userAiMode.value

                val goalsSummary = if (goalsList.isEmpty()) "No active goals set."
                else goalsList.joinToString("\n") { "• ${it.title} [Progress: ${it.progress}%, Type: ${it.type}, Status: ${it.status}]" }

                val habitsSummary = if (habitsList.isEmpty()) "No active habits."
                else habitsList.joinToString("\n") { "• ${it.name} [Category: ${it.category}, Target Duration: ${it.targetDuration}m]" }

                val last7DoneSummary = if (last7TasksDone.isEmpty()) "None completed in the last 7 days."
                else last7TasksDone.joinToString("\n") { "• ${it.title} [Category: ${it.category}, Priority: ${it.priority}${if (it.estimatedMinutes != null) ", Est: ${it.estimatedMinutes}m" else ""}]" }

                val last7PendingSummary = if (last7TasksPending.isEmpty()) "No pending tasks."
                else last7TasksPending.take(7).joinToString("\n") { "• ${it.title} [Category: ${it.category}, Priority: ${it.priority}]" }

                val last7JournalsSummary = if (last7Journals.isEmpty()) "No journal reflections in the last 7 days."
                else last7Journals.joinToString("\n\n") { j ->
                    val lines = mutableListOf<String>()
                    lines.add("• Date ${j.date}: Mood ${j.mood ?: "-"}/10, Energy ${j.energy ?: "-"}/10, Productivity ${j.productivity ?: "-"}/10, Sleep ${j.sleepQuality ?: "-"}/10 (${j.sleepStartTime ?: "?"}-${j.sleepEndTime ?: "?"})")
                    val notesList = mutableListOf<String>()
                    if (!j.energyNote.isNullOrBlank()) notesList.add("Energy Cause: ${j.energyNote.take(120)}")
                    if (!j.moodNote.isNullOrBlank()) notesList.add("Mood Cause: ${j.moodNote.take(120)}")
                    if (!j.productivityNote.isNullOrBlank()) notesList.add("Prod Note: ${j.productivityNote.take(120)}")
                    if (!j.gratitude.isNullOrBlank()) notesList.add("Grateful For: ${j.gratitude.take(120)}")
                    if (!j.worries.isNullOrBlank()) notesList.add("Worries/Anxieties: ${j.worries.take(120)}")
                    if (!j.reflections.isNullOrBlank()) notesList.add("Reflections: ${j.reflections.take(150)}")
                    if (notesList.isNotEmpty()) {
                        lines.add("  Context Notes: " + notesList.joinToString(" | "))
                    }
                    lines.joinToString("\n")
                }

                val olderJournals = journalsList.filter { it.date < from7DateStr }
                val olderWorries = olderJournals.mapNotNull { it.worries }.filter { it.isNotBlank() }.take(4)
                val olderGratitude = olderJournals.mapNotNull { it.gratitude }.filter { it.isNotBlank() }.take(4)
                val olderNotesSummary = if (olderWorries.isNotEmpty() || olderGratitude.isNotEmpty()) {
                    val parts = mutableListOf<String>()
                    if (olderGratitude.isNotEmpty()) parts.add("Past Gratitude Highlights: ${olderGratitude.joinToString("; ").take(180)}")
                    if (olderWorries.isNotEmpty()) parts.add("Past Worries/Anxieties: ${olderWorries.joinToString("; ").take(180)}")
                    parts.joinToString(" | ")
                } else "No additional historical notes."

                val structureInstructions = if (selectedMode.equals("Compact", ignoreCase = true)) """
                    --- COACHING RESPONSE STRUCTURE (IN $selectedLanguage - COMPACT MODE) ---
                    Please write a CONCISE, PUNCHY summary (under 120 words total). Do NOT write long paragraphs.
                    1. ⚡ **Quick Take**: A 1-2 sentence overview of user momentum.
                    2. 💡 **Core Insight**: 1 main observation connecting biometrics/energy with completion.
                    3. 🎯 **Next Step**: 2 high-priority micro-actions for next week.
                """.trimIndent() else """
                    --- COACHING RESPONSE STRUCTURE (IN $selectedLanguage - DETAILED MODE) ---
                    Please format your output cleanly in Markdown with high visual appeal and clear headings:
                    1. 🌟 **Personalized Welcome & Mindset Overview**: Empathetic acknowledgment of where they are in their journey (mindful of their $diffDays day tenure).
                    2. 🔍 **7-Day Deep-Dive & Biometric Patterns**: Insightful correlation between their energy, sleep, mood, and task execution over the past week.
                    3. 📈 **Goal Alignment & Strategy**: Connecting their recent efforts to their active goals.
                    4. 🎯 **3 Actionable Steps for Next Week**: Direct, high-impact micro-actions they can take immediately.
                """.trimIndent()

                val prompt = """
                    You are a world-class cognitive co-pilot and empathetic personal productivity coach.
                    TARGET OUTPUT LANGUAGE: $selectedLanguage. YOU MUST WRITE YOUR ENTIRE RESPONSE STRICTLY IN $selectedLanguage.

                    --- USER TENURE & METHODOLOGY CONTEXT ---
                    - Account Activity Tenure: User has been active on this system for $diffDays day(s) (First recorded log date: $earliestDateStr).
                    ${if (diffDays <= 3) "CRITICAL COACHING NOTE: The user is BRAND NEW to this app ($diffDays day(s) old). Do NOT say 'you only entered 1 log in the last 30 days'. Warmly welcome them, celebrate their initial entries, recognize that they are setting up their system, and provide encouraging, step-by-step guidance for building their routine!" else "User is an established app user ($diffDays days active). Focus on consistency, momentum, and optimizing their routine."}

                    --- ACTIVE GOALS & HABITS ---
                    Active Goals:
                    $goalsSummary

                    Configured Habits:
                    $habitsSummary

                    --- LAST 7 DAYS DETAILED ACTIVITY ---
                    Completed Tasks (Last 7 Days):
                    $last7DoneSummary

                    Pending Tasks (Top 7):
                    $last7PendingSummary

                    Habit Check-ins (Last 7 Days): ${last7HabitLogs.size} logs

                    Journal Reflections & Biometrics (Last 7 Days):
                    $last7JournalsSummary

                    --- PAST 30 DAYS MACRO SUMMARY ---
                    - Total Completed Tasks (30 Days): ${last30TasksDone.size}
                    - Total Habit Check-ins (30 Days): ${habitLogsList.size}
                    - Journal Entries Logged (30 Days): ${journalsList.size}
                    - 30-Day Averages: Energy ($avgEnergy30/10), Mood ($avgMood30/10), Productivity ($avgProd30/10), Sleep Quality ($avgSleep30/10)
                    - 30-Day Note Themes & Historical Context: $olderNotesSummary

                    $structureInstructions
                """.trimIndent()

                val apiKey = getEffectiveGeminiApiKey()
                if (apiKey.isBlank()) {
                    _aiAnalysisState.value = AiAnalysisState.Error("Please enter your Gemini API Key in the setup section above to generate AI insights.")
                    return@launch
                }

                val request = GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt))))
                )

                val response = callGeminiWithFallback(apiKey, request)
                val resultText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!resultText.isNullOrBlank()) {
                    _aiAnalysisState.value = AiAnalysisState.Success(resultText)
                } else {
                    _aiAnalysisState.value = AiAnalysisState.Error("Received empty response from Gemini API.")
                }
            } catch (e: Exception) {
                val errorMsg = formatGeminiErrorMessage(e)
                _aiAnalysisState.value = AiAnalysisState.Error(errorMsg)
            }
        }
    }

    private suspend fun callGeminiWithFallback(apiKey: String, request: GeminiRequest): GeminiResponse {
        val models = listOf("gemini-2.5-flash", "gemini-3.5-flash", "gemini-3.1-flash-lite-preview")
        var lastException: Exception? = null

        for ((index, model) in models.withIndex()) {
            try {
                return RetrofitClient.service.generateContent(model = model, apiKey = apiKey, request = request)
            } catch (e: HttpException) {
                lastException = e
                val code = e.code()
                // If temporary server capacity (503), rate limit (429), or gateway issue (502/504), retry with next model
                if (code == 503 || code == 429 || code == 502 || code == 504 || code == 500) {
                    if (index < models.size - 1) {
                        kotlinx.coroutines.delay(1000L * (index + 1))
                        continue
                    }
                }
                throw e
            } catch (e: java.net.SocketTimeoutException) {
                lastException = e
                if (index < models.size - 1) {
                    kotlinx.coroutines.delay(1000L)
                    continue
                }
                throw e
            } catch (e: Exception) {
                throw e
            }
        }
        throw lastException ?: Exception("Failed to contact Gemini API")
    }

    fun getEffectiveGeminiApiKey(): String {
        val userKey = _userGeminiApiKey.value.trim()
        if (userKey.isNotBlank()) return userKey
        return try {
            com.example.BuildConfig.GEMINI_API_KEY
        } catch (e: Throwable) {
            ""
        }
    }

    private fun formatGeminiErrorMessage(e: Throwable): String {
        return when (e) {
            is HttpException -> {
                val code = e.code()
                val errBody = try { e.response()?.errorBody()?.string() } catch (_: Exception) { null }
                when (code) {
                    400 -> "Invalid request or API key (HTTP 400). Please verify your Gemini API key in Settings."
                    403 -> "Access denied (HTTP 403). Ensure Generative Language API is enabled for your Google Cloud / AI Studio project."
                    404 -> "Model endpoint not found (HTTP 404)."
                    429 -> "Rate limit reached (HTTP 429). Google's API quota was temporarily exceeded. Please try again in a moment."
                    503 -> "Google Gemini server is currently experiencing temporary high demand (HTTP 503). This is on Google's servers. Please tap again in a moment."
                    else -> "Gemini API error (HTTP $code)${if (!errBody.isNullOrBlank()) ": ${errBody.take(120)}" else ""}."
                }
            }
            is java.net.UnknownHostException -> "Unable to reach Gemini API. Please check your internet connection."
            is java.net.SocketTimeoutException -> "Gemini request timed out. Please try again."
            else -> e.localizedMessage ?: e.message ?: "Connection error. Please check network."
        }
    }

    // --- AI Goal Planning Engine ---
    fun planGoalWithAI(
        title: String,
        description: String?,
        type: String = "LONG_TERM",
        category: String = "Others",
        targetDate: String? = null,
        existingGoalId: Int? = null,
        color: String = "#d0bcff",
        onSuccess: (goalId: Int) -> Unit = {},
        onError: (String) -> Unit = {}
    ) {
        val user = currentUser.value ?: return
        if (title.isBlank()) {
            showToast("Please enter a goal title first")
            onError("Please enter a goal title first")
            return
        }

        viewModelScope.launch {
            _aiGoalPlanState.value = AiPlanState.Loading
            try {
                val apiKey = getEffectiveGeminiApiKey()
                if (apiKey.isBlank()) {
                    val msg = "Please enter your Gemini API Key in Settings or Analytics to enable AI Planning."
                    _aiGoalPlanState.value = AiPlanState.Error(msg)
                    onError(msg)
                    return@launch
                }

                val targetLang = _userAiLanguage.value.ifBlank { "English" }
                val targetMode = _userAiMode.value.ifBlank { "Detailed" }

                val styleInstruction = if (targetMode == "Compact") {
                    """
                    WRITING STYLE (COMPACT / SUMMARIZED):
                    - Keep all text concise, punchy, and short.
                    - Titles: crisp, direct, and actionable (2 to 6 words).
                    - Descriptions: 1 brief sentence or practical tip (or null/empty if self-explanatory).
                    """.trimIndent()
                } else {
                    """
                    WRITING STYLE (ACTIONABLE & HELPFUL):
                    - Provide clear, actionable, high-utility titles and helpful tips in descriptions.
                    - Keep explanations practical and focused on real-world execution.
                    """.trimIndent()
                }

                val prompt = """
                    You are a hyper-intelligent, pragmatic cognitive planning assistant.
                    Your job is to break down a goal into an accurate, realistic, and appropriately sized action plan.

                    Goal Title: $title
                    ${if (!description.isNullOrBlank()) "Goal Description: $description" else ""}
                    ${if (!category.isNullOrBlank()) "Category: $category" else ""}
                    ${if (!targetDate.isNullOrBlank()) "Target Date: $targetDate" else ""}

                    CRITICAL ADAPTIVE SCOPE RULES (DO NOT OVER-ENGINEER):
                    1. FIRST, analyze the actual complexity and scale of the goal:
                       - SIMPLE CHORE / ERRAND / SINGLE-DAY TASK (e.g. "وسایل پاستا بخرم", "خرید از سوپرمارکت", "Clean my desk", "Call the doctor", "Pay electric bill", "Fix bike tire"):
                         -> Create EXACTLY 1 Milestone with only 1 to 3 direct, practical Steps (e.g. Step 1: "تهیه لیست اقلام لازم", Step 2: "خرید از فروشگاه").
                         -> NEVER create artificial phases, research phases, or redundant bureaucracy for simple tasks!
                       - SHORT / SMALL PROJECT (e.g. "Prepare slide deck for meeting", "Cook a 3-course dinner", "Setup dev environment"):
                         -> Create 1 to 2 Milestones, each with 2 to 3 concise Steps.
                       - MEDIUM PROJECT (e.g. "Learn SQL fundamentals", "Renovate home office", "Write 2000-word article"):
                         -> Create 2 to 3 Milestones, each with 2 to 4 Steps.
                       - LARGE / MULTI-MONTH GOAL (e.g. "Launch a SaaS product", "Train for a full marathon", "Pass CFA exam"):
                         -> Create 3 to 4 sequential Milestones, each with 3 to 5 Steps.

                    2. REALISM & ACTIONABILITY:
                       - Only include steps that are genuinely required to achieve the goal.
                       - Eliminate all filler steps, fluff, and unnecessary overhead.

                    3. LANGUAGE REQUIREMENT:
                       - You MUST write the entire JSON response (all milestone titles, descriptions, step titles, step descriptions) in the same language as the goal title (or $targetLang). If Persian (Farsi), write natural, fluent Persian.

                    $styleInstruction

                    Output ONLY a valid JSON object matching this exact schema (no markdown, no other text):
                    {
                      "milestones": [
                        {
                          "title": "Milestone Title",
                          "description": "Brief milestone context or outcome",
                          "steps": [
                            {
                              "title": "Actionable Step 1",
                              "description": "Short tip or detail"
                            }
                          ]
                        }
                      ]
                    }
                """.trimIndent()

                val request = GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt))))
                )

                val response = callGeminiWithFallback(apiKey, request)
                val responseText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text

                if (responseText.isNullOrBlank()) {
                    val msg = "Empty response received from AI. Check network connection."
                    _aiGoalPlanState.value = AiPlanState.Error(msg)
                    onError(msg)
                    return@launch
                }

                val cleanJson = responseText.substringAfter("{").substringBeforeLast("}").let { "{$it}" }
                val jsonObj = org.json.JSONObject(cleanJson)
                val milestonesArr = jsonObj.optJSONArray("milestones") ?: org.json.JSONArray()

                if (milestonesArr.length() == 0) {
                    val msg = "Could not parse milestones from AI response."
                    _aiGoalPlanState.value = AiPlanState.Error(msg)
                    onError(msg)
                    return@launch
                }

                // Determine or create Goal
                val targetGoalId: Int = if (existingGoalId != null) {
                    existingGoalId
                } else {
                    val newGoal = Goal(
                        userId = user.id,
                        title = title.trim(),
                        description = description?.takeIf { it.isNotBlank() },
                        type = type,
                        category = if (category.isBlank()) "Others" else category,
                        targetDate = targetDate?.takeIf { it.isNotBlank() },
                        color = color,
                        createdAt = getTodayISO()
                    )
                    repository.insertGoal(newGoal).toInt()
                }

                val existingMilestones = repository.getMilestonesList(targetGoalId)
                val existingRootCount = existingMilestones.count { it.parentId == null }

                var totalMilestonesAdded = 0
                var totalStepsAdded = 0
                var prevMilestoneId: Int? = if (existingMilestones.any { it.parentId == null }) {
                    existingMilestones.filter { it.parentId == null }.maxByOrNull { it.orderIndex }?.id
                } else null

                for (i in 0 until milestonesArr.length()) {
                    val mObj = milestonesArr.getJSONObject(i)
                    val mTitle = mObj.optString("title", "Milestone ${existingRootCount + i + 1}")
                    val mDesc = mObj.optString("description", "").ifBlank { null }
                    val isFirstInSeries = (existingRootCount == 0 && i == 0)
                    val milestoneStatus = if (isFirstInSeries) "IN_PROGRESS" else "NOT_STARTED"

                    val parentMilestone = GoalMilestone(
                        goalId = targetGoalId,
                        parentId = null,
                        dependsOnMilestoneId = if (isFirstInSeries) null else prevMilestoneId,
                        title = mTitle.trim(),
                        description = mDesc,
                        targetDate = targetDate,
                        dueTime = null,
                        completed = false,
                        status = milestoneStatus,
                        completedAt = null,
                        dependencyType = "SEQUENTIAL",
                        orderIndex = existingRootCount + i,
                        createdAt = getTodayISO()
                    )

                    val parentMilestoneId = repository.insertMilestone(parentMilestone, user.id).toInt()
                    prevMilestoneId = parentMilestoneId
                    totalMilestonesAdded++

                    val stepsArr = mObj.optJSONArray("steps") ?: org.json.JSONArray()
                    for (j in 0 until stepsArr.length()) {
                        val sObj = stepsArr.getJSONObject(j)
                        val sTitle = sObj.optString("title", "Step ${j + 1}")
                        val sDesc = sObj.optString("description", "").ifBlank { null }

                        if (sTitle.isNotBlank()) {
                            val stepMilestone = GoalMilestone(
                                goalId = targetGoalId,
                                parentId = parentMilestoneId,
                                title = sTitle.trim(),
                                description = sDesc,
                                targetDate = targetDate,
                                dueTime = null,
                                completed = false,
                                completedAt = null,
                                dependencyType = "SEQUENTIAL",
                                orderIndex = j,
                                createdAt = getTodayISO()
                            )
                            repository.insertMilestone(stepMilestone, user.id)
                            totalStepsAdded++
                        }
                    }
                }

                repository.recalculateGoalProgressAndSync(targetGoalId, user.id)
                _aiGoalPlanState.value = AiPlanState.Success(title, totalMilestonesAdded, totalStepsAdded)
                showToast("✨ AI planned goal with $totalMilestonesAdded milestones & $totalStepsAdded steps!")
                onSuccess(targetGoalId)
            } catch (e: Exception) {
                val errorMsg = formatGeminiErrorMessage(e)
                _aiGoalPlanState.value = AiPlanState.Error(errorMsg)
                onError(errorMsg)
            }
        }
    }

    fun clearAiPlanState() {
        _aiGoalPlanState.value = AiPlanState.Idle
    }

    // --- Energy Actions ---
    fun logEnergy(level: Int, notes: String?) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            val sdf = SimpleDateFormat("HH:mm", Locale.getDefault())
            val newLog = EnergyLog(
                userId = user.id,
                date = getTodayISO(),
                time = sdf.format(Date()),
                energyLevel = level,
                notes = notes,
                createdAt = getTodayISO()
            )
            repository.insertEnergyLog(newLog)
            showToast("Energy logged at ${newLog.time}: $level/10")
        }
    }

    // --- Helper Math Core Streak Algorithm with Day Off Support ---
    private fun calculateStreak(habit: Habit, logs: List<HabitLog>, allDayOffs: List<HabitDayOff>): StreakInfo {
        val habitDayOffDates = allDayOffs
            .filter { it.habitId == null || it.habitId == habit.id }
            .map { it.date }
            .toSet()

        val sortedLogs = logs.sortedBy { it.date }
        val logMap = logs.associateBy { it.date }
        val todayStr = getTodayISO()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())

        var tempStreak = 0
        var maxStreak = 0
        var consecutiveMinimum = 0
        var consecutiveForgiven = 0
        var fullCount = 0
        var minCount = 0
        var forgivenCount = 0

        // If we have logs, walk through the date range from first log to today
        if (sortedLogs.isNotEmpty()) {
            val firstDateStr = sortedLogs.first().date
            val firstCal = Calendar.getInstance()
            try {
                sdf.parse(firstDateStr)?.let { firstCal.time = it }
            } catch (e: Exception) {}

            val todayCal = Calendar.getInstance()
            try {
                sdf.parse(todayStr)?.let { todayCal.time = it }
            } catch (e: Exception) {}

            val walkCal = firstCal.clone() as Calendar
            while (!walkCal.after(todayCal)) {
                val dStr = sdf.format(walkCal.time)
                val log = logMap[dStr]
                val isDayOff = habitDayOffDates.contains(dStr)

                if (log != null) {
                    when (log.status) {
                        "FULL" -> {
                            tempStreak++
                            consecutiveForgiven = 0
                            consecutiveMinimum = 0
                            fullCount++
                        }
                        "MINIMUM" -> {
                            consecutiveMinimum++
                            if (consecutiveMinimum <= 2) {
                                tempStreak++
                            } else {
                                tempStreak = 0
                            }
                            consecutiveForgiven = 0
                            minCount++
                        }
                        "FORGIVEN" -> {
                            consecutiveForgiven++
                            if (consecutiveForgiven <= 1) {
                                tempStreak++
                            } else {
                                tempStreak = 0
                            }
                            consecutiveMinimum = 0
                            forgivenCount++
                        }
                        else -> {
                            tempStreak = 0
                        }
                    }
                } else if (isDayOff) {
                    // Day off with no log: Keep tempStreak intact (not broken, not incremented)
                } else if (dStr < todayStr) {
                    // Normal past day missed: reset streak
                    tempStreak = 0
                    consecutiveMinimum = 0
                    consecutiveForgiven = 0
                }
                maxStreak = maxOf(maxStreak, tempStreak)
                walkCal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }

        // Current Streak calculation (looking backward from today/yesterday)
        var currentStreak = 0
        var curConsecMinimum = 0
        var curConsecForgiven = 0

        val cal = Calendar.getInstance()

        // If logged today, start from today.
        // If not logged today, start from yesterday (whether today is day-off or in-progress).
        val hasLogToday = logMap.containsKey(todayStr)
        if (!hasLogToday) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }

        var gapFound = false
        var iterations = 0

        while (iterations < 365) {
            val dateToCheck = sdf.format(cal.time)
            val log = logMap[dateToCheck]
            val isDayOff = habitDayOffDates.contains(dateToCheck)

            if (log != null) {
                when (log.status) {
                    "FULL" -> {
                        currentStreak++
                        curConsecForgiven = 0
                        curConsecMinimum = 0
                    }
                    "MINIMUM" -> {
                        curConsecMinimum++
                        if (curConsecMinimum <= 2) {
                            currentStreak++
                        } else {
                            break
                        }
                        curConsecForgiven = 0
                    }
                    "FORGIVEN" -> {
                        curConsecForgiven++
                        if (curConsecForgiven <= 1) {
                            currentStreak++
                        } else {
                            break
                        }
                        curConsecMinimum = 0
                    }
                    else -> break
                }
            } else if (isDayOff) {
                // Day off excused with no log! Streak not broken, just continue backward.
            } else {
                // Gap in logging on a non-excused day breaks the streak
                gapFound = true
                break
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
            iterations++
        }

        return StreakInfo(
            habitId = habit.id,
            habitName = habit.name,
            habitColor = habit.color,
            currentStreak = if (gapFound && currentStreak == 0) 0 else currentStreak,
            maxStreak = maxOf(maxStreak, currentStreak),
            totalLogs = logs.size,
            fullCount = fullCount,
            minimumCount = minCount,
            forgivenCount = forgivenCount
        )
    }

    // --- Global Utility Dates ---
    fun getTodayISO(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        return sdf.format(Date())
    }

    fun formatDate(dateStr: String): String {
        return try {
            val sdfInput = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdfInput.parse(dateStr) ?: return dateStr
            val sdfOutput = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
            sdfOutput.format(date)
        } catch (e: Exception) {
            dateStr
        }
    }

    fun formatDateWithDay(dateStr: String): String {
        return try {
            val sdfInput = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdfInput.parse(dateStr) ?: return dateStr
            val sdfOutput = SimpleDateFormat("EEEE, MMMM d, yyyy", Locale.getDefault())
            sdfOutput.format(date)
        } catch (e: Exception) {
            dateStr
        }
    }

    fun formatShortDate(dateStr: String): String {
        return try {
            val sdfInput = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
            val date = sdfInput.parse(dateStr) ?: return dateStr
            val sdfOutput = SimpleDateFormat("MMM dd", Locale.getDefault())
            sdfOutput.format(date)
        } catch (e: Exception) {
            dateStr
        }
    }
}

data class StreakInfo(
    val habitId: Int,
    val habitName: String,
    val habitColor: String,
    val currentStreak: Int,
    val maxStreak: Int,
    val totalLogs: Int,
    val fullCount: Int,
    val minimumCount: Int,
    val forgivenCount: Int
)
