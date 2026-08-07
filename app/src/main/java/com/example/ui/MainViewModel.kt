package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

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

    // User Custom Gemini API Key State
    private val prefs = application.getSharedPreferences("copilot_prefs", android.content.Context.MODE_PRIVATE)
    private val _userGeminiApiKey = MutableStateFlow(prefs.getString("gemini_api_key", "") ?: "")
    val userGeminiApiKey: StateFlow<String> = _userGeminiApiKey.asStateFlow()

    fun saveGeminiApiKey(key: String) {
        val trimmed = key.trim()
        prefs.edit().putString("gemini_api_key", trimmed).apply()
        _userGeminiApiKey.value = trimmed
        showToast(if (trimmed.isNotBlank()) "Gemini API Key saved!" else "Gemini API Key cleared.")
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
    fun addGoal(title: String, description: String?, type: String, targetDate: String?, color: String) {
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
                targetDate = targetDate,
                color = color,
                createdAt = getTodayISO()
            )
            repository.insertGoal(newGoal)
            showToast("Goal '$title' created!")
        }
    }

    fun updateGoal(goal: Goal) {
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

    fun addMilestone(goalId: Int, title: String, description: String?, targetDate: String?) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            if (title.isBlank()) {
                showToast("Milestone title is required")
                return@launch
            }
            val milestone = GoalMilestone(
                goalId = goalId,
                title = title,
                description = description,
                targetDate = targetDate,
                completed = false,
                completedAt = null,
                createdAt = getTodayISO()
            )
            repository.insertMilestone(milestone, user.id)
            showToast("Milestone added")
        }
    }

    fun toggleMilestone(milestone: GoalMilestone, completed: Boolean) {
        viewModelScope.launch {
            repository.toggleMilestone(milestone, completed)
            showToast(if (completed) "Milestone completed!" else "Milestone unchecked")
        }
    }

    fun deleteMilestone(milestoneId: Int, goalId: Int) {
        viewModelScope.launch {
            repository.deleteMilestone(milestoneId, goalId)
            showToast("Milestone removed")
        }
    }

    // --- Task Actions ---
    fun addTask(
        title: String,
        description: String?,
        priority: String = "MEDIUM",
        category: String = "OTHER",
        goalId: Int? = null,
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
                category = if (category.isBlank()) "OTHER" else category,
                createdAt = getTodayISO(),
                completedAt = null
            )
            repository.insertTask(newTask)
            showToast("Task created")
        }
    }

    fun updateTaskStatus(task: Task, newStatus: String) {
        viewModelScope.launch {
            val completedAt = if (newStatus == "DONE") getTodayISO() else null
            repository.updateTask(task.copy(status = newStatus, completedAt = completedAt))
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
        reflections: String?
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

                val cal = Calendar.getInstance()
                cal.add(Calendar.DAY_OF_YEAR, -30)
                val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val fromDateStr = sdf.format(cal.time)

                val tasksList = repository.getAllTasks(user.id).firstOrNull() ?: emptyList()
                val completedTasks = tasksList.filter { it.status == "DONE" && (it.completedAt ?: "") >= fromDateStr }
                val habitLogsList = repository.getHabitLogsFromDate(user.id, fromDateStr).firstOrNull() ?: emptyList()
                val journalsList = repository.getJournalsFromDate(user.id, fromDateStr).firstOrNull() ?: emptyList()

                val tasksByCategory = completedTasks.groupBy { it.category }.mapValues { it.value.size }
                val avgEnergy = journalsList.mapNotNull { it.energy }.let { if (it.isNotEmpty()) "%.1f".format(it.average()) else "N/A" }
                val avgMood = journalsList.mapNotNull { it.mood }.let { if (it.isNotEmpty()) "%.1f".format(it.average()) else "N/A" }
                val avgProductivity = journalsList.mapNotNull { it.productivity }.let { if (it.isNotEmpty()) "%.1f".format(it.average()) else "N/A" }

                val prompt = """
                    You are a cognitive co-pilot and personal productivity AI coach.
                    Analyze this 30-day productivity & wellness summary:
                    - Completed Tasks: ${completedTasks.size} (Categories: $tasksByCategory)
                    - Habit Check-ins: ${habitLogsList.size}
                    - Averages over 30 days: Energy ($avgEnergy/10), Mood ($avgMood/10), Productivity ($avgProductivity/10)
                    
                    Please provide a concise, high-value report with:
                    1. 💡 **Key Observation**: 1 key pattern or win.
                    2. 📊 **Productivity & Energy Insight**: How energy correlates with output.
                    3. 🎯 **Actionable Strategy**: 1 specific recommendation for next week.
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
