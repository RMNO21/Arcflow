package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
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
            val defaultUsername = "copilot_user"
            var user = repository.getUserByUsername(defaultUsername)
            if (user == null) {
                val todayStr = getTodayISO()
                val newUser = User(
                    username = defaultUsername,
                    passwordHash = "local_bypass",
                    displayName = "Co-Pilot Pro",
                    createdAt = todayStr
                )
                val newId = repository.registerUser(newUser)
                user = newUser.copy(id = newId.toInt())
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

    // Streaks calculation derived from habits & logs
    val streaks: Flow<List<StreakInfo>> = combine(habits, habitLogs) { habitList, logsList ->
        habitList.map { habit ->
            calculateStreak(habit, logsList.filter { it.habitId == habit.id })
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
                title = title,
                description = description,
                targetDate = targetDate,
                dueTime = dueTime,
                completed = false,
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

            validSteps.forEachIndexed { idx, step ->
                val milestone = GoalMilestone(
                    goalId = goalId,
                    parentId = parentId,
                    title = step.first.trim(),
                    description = step.second?.takeIf { it.isNotBlank() },
                    targetDate = targetDate,
                    dueTime = dueTime,
                    completed = false,
                    completedAt = null,
                    dependencyType = "SEQUENTIAL",
                    orderIndex = siblingCount + idx,
                    createdAt = getTodayISO()
                )
                repository.insertMilestone(milestone, user.id)
            }
            showToast("Added ${validSteps.size} step(s)")
        }
    }

    fun updateStepDetails(
        milestone: GoalMilestone,
        title: String,
        description: String?,
        targetDate: String?,
        dueTime: String?
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            repository.updateStepDetails(
                milestone = milestone,
                title = title.trim(),
                description = description?.takeIf { it.isNotBlank() },
                targetDate = targetDate,
                dueTime = dueTime,
                userId = user.id
            )
            showToast("Step updated")
        }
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

                val apiKey = _userGeminiApiKey.value.trim()
                if (apiKey.isBlank()) {
                    _aiAnalysisState.value = AiAnalysisState.Error("Please enter your Gemini API Key in the setup section above to generate AI insights.")
                    return@launch
                }

                val request = GeminiRequest(
                    contents = listOf(GeminiContent(parts = listOf(GeminiPart(text = prompt))))
                )

                val response = RetrofitClient.service.generateContent(apiKey, request)
                val resultText = response.candidates?.firstOrNull()?.content?.parts?.firstOrNull()?.text
                if (!resultText.isNullOrBlank()) {
                    _aiAnalysisState.value = AiAnalysisState.Success(resultText)
                } else {
                    _aiAnalysisState.value = AiAnalysisState.Error("Check network connection")
                }
            } catch (e: Exception) {
                _aiAnalysisState.value = AiAnalysisState.Error("Check network connection")
            }
        }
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

    // --- Helper Math Core Streak Algorithm ---
    private fun calculateStreak(habit: Habit, logs: List<HabitLog>): StreakInfo {
        val sortedLogs = logs.sortedBy { it.date }
        
        var tempStreak = 0
        var maxStreak = 0
        var consecutiveMinimum = 0
        var consecutiveForgiven = 0
        
        var fullCount = 0
        var minCount = 0
        var forgivenCount = 0

        // Track streaks
        for (log in sortedLogs) {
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
            }
            maxStreak = maxOf(maxStreak, tempStreak)
        }

        // Current Streak calculation (must look backward from today/yesterday)
        val todayStr = getTodayISO()
        val logMap = logs.associateBy { it.date }
        
        var currentStreak = 0
        var curConsecMinimum = 0
        var curConsecForgiven = 0
        
        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        
        // Start from yesterday or today
        // If there's a log today, start today. Else check yesterday to see if streak is still alive.
        val hasLogToday = logMap.containsKey(todayStr)
        if (!hasLogToday) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        
        var gapFound = false
        var iterations = 0
        
        while (iterations < 365) {
            val dateToCheck = sdf.format(cal.time)
            val log = logMap[dateToCheck]
            
            if (log == null) {
                // Gap in logging breaks the streak
                gapFound = true
                break
            } else {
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
                            break // Breaks current streak
                        }
                        curConsecForgiven = 0
                    }
                    "FORGIVEN" -> {
                        curConsecForgiven++
                        if (curConsecForgiven <= 1) {
                            currentStreak++
                        } else {
                            break // Breaks current streak
                        }
                        curConsecMinimum = 0
                    }
                    else -> break
                }
            }
            cal.add(Calendar.DAY_OF_YEAR, -1)
            iterations++
        }

        return StreakInfo(
            habitId = habit.id,
            habitName = habit.name,
            habitColor = habit.color,
            currentStreak = if (gapFound && currentStreak == 0) 0 else currentStreak,
            maxStreak = maxStreak,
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
