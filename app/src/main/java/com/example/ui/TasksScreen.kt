package com.example.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Goal
import com.example.data.Habit
import com.example.data.Task
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(viewModel: MainViewModel) {
    val tasks by viewModel.tasks.collectAsState(initial = emptyList())
    val habits by viewModel.habits.collectAsState(initial = emptyList())
    val goals by viewModel.goals.collectAsState(initial = emptyList())
    val taskTimers by viewModel.taskTimers.collectAsState()
    val userCategories by viewModel.userCategories.collectAsState()

    var statusFilter by remember { mutableStateOf("Active") }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<Task?>(null) }

    val filteredTasks = tasks.filter { task ->
        val deadlineInfo = DeadlineUtils.formatRelativeDeadline(task.dueDate, task.dueTime)
        val isOverdue = deadlineInfo?.isOverdue == true
        when (statusFilter) {
            "Active" -> task.status != "DONE" && !isOverdue
            "Overdue" -> task.status != "DONE" && isOverdue
            "Completed" -> task.status == "DONE"
            else -> true
        }
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddTaskDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_task_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Task")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text(
                text = "Tasks & Operations",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Uncompleted / Completed / All Status Filters
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val filters = listOf("Active", "Overdue", "Completed", "All")
                items(filters) { filter ->
                    FilterChip(
                        selected = statusFilter == filter,
                        onClick = { statusFilter = filter },
                        label = { Text(filter) },
                        modifier = Modifier.testTag("task_status_chip_$filter")
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (filteredTasks.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.List,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No tasks found in $statusFilter",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(filteredTasks, key = { it.id }) { task ->
                        val timerState = taskTimers[task.id]
                        val goal = goals.find { it.id == task.goalId }
                        val linkedHabit = habits.find { it.id == task.habitId }

                        TaskCardItem(
                            task = task,
                            goal = goal,
                            linkedHabit = linkedHabit,
                            timerState = timerState,
                            onStart = { viewModel.startTaskTimer(task.id, task.setDurationEnabled, task.estimatedMinutes) },
                            onPause = { viewModel.pauseTaskTimer(task.id) },
                            onComplete = { viewModel.completeTaskWithTimer(task.id) },
                            onCancel = { viewModel.cancelTaskTimer(task.id) },
                            onEdit = { taskToEdit = task },
                            onDelete = { viewModel.deleteTask(task.id) },
                            onStatusToggle = {
                                val nextStatus = if (task.status == "DONE") "TODO" else "DONE"
                                viewModel.updateTaskStatus(task, nextStatus)
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddTaskDialog) {
        AddTaskDialog(
            activeGoals = goals.filter { it.status == "ACTIVE" },
            activeHabits = habits.filter { it.active },
            categories = userCategories,
            onDismiss = { showAddTaskDialog = false },
            onConfirm = { title, desc, priority, category, goalId, habitId, dueDate, dueTime, repeatType, repeatDay, setDuration, estMinutes ->
                viewModel.addTask(
                    title = title,
                    description = desc,
                    priority = priority,
                    category = category,
                    goalId = goalId,
                    habitId = habitId,
                    dueDate = dueDate,
                    dueTime = dueTime,
                    repeatType = repeatType,
                    repeatDayOfWeek = repeatDay,
                    setDurationEnabled = setDuration,
                    estimatedMinutes = estMinutes
                )
                showAddTaskDialog = false
            }
        )
    }

    taskToEdit?.let { task ->
        EditTaskDialog(
            task = task,
            activeGoals = goals.filter { it.status == "ACTIVE" },
            activeHabits = habits.filter { it.active },
            categories = userCategories,
            onDismiss = { taskToEdit = null },
            onConfirm = { updatedTask ->
                viewModel.updateTask(updatedTask)
                taskToEdit = null
            }
        )
    }
}

@Composable
fun TaskCardItem(
    task: Task,
    goal: Goal?,
    linkedHabit: Habit?,
    timerState: TaskTimerState?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStatusToggle: () -> Unit
) {
    var isExpanded by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}")
            .clickable { isExpanded = !isExpanded },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (task.status == "DONE")
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
            else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            // Main Compact Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onStatusToggle,
                    modifier = Modifier
                        .size(36.dp)
                        .testTag("task_checkbox_${task.id}")
                ) {
                    Icon(
                        imageVector = if (task.status == "DONE") Icons.Default.CheckCircle else Icons.Outlined.Circle,
                        contentDescription = "Toggle status",
                        tint = if (task.status == "DONE") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(6.dp))

                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (task.status == "DONE") TextDecoration.LineThrough else TextDecoration.None
                        ),
                        color = if (task.status == "DONE") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Compact Subtitle indicators
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 2.dp)
                    ) {
                        // Category Badge
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = task.category,
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 10.sp,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }

                        // Priority Badge
                        val priorityColor = when (task.priority.uppercase()) {
                            "URGENT" -> Color(0xFFFF5252)
                            "HIGH" -> Color(0xFFFF9800)
                            "MEDIUM" -> Color(0xFF4CAF50)
                            else -> Color(0xFF9E9E9E)
                        }
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = priorityColor.copy(alpha = 0.15f)
                        ) {
                            Text(
                                text = task.priority,
                                style = MaterialTheme.typography.labelSmall,
                                color = priorityColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            )
                        }

                        if (linkedHabit != null) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer
                            ) {
                                Text(
                                    text = "🔁 ${linkedHabit.name}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        } else if (goal != null) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "🎯 ${goal.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }

                        val relativeDeadline = remember(task.dueDate, task.dueTime) {
                            DeadlineUtils.formatRelativeDeadline(task.dueDate, task.dueTime)
                        }
                        if (relativeDeadline != null) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = relativeDeadline.textColor.copy(alpha = 0.15f)
                            ) {
                                Text(
                                    text = "⏳ ${relativeDeadline.displayText}",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 10.sp,
                                    color = relativeDeadline.textColor,
                                    fontWeight = FontWeight.Bold,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                // Expand/Collapse icon arrow
                IconButton(
                    onClick = { isExpanded = !isExpanded },
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse" else "Expand",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Expanded Details Section
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 8.dp, start = 42.dp, end = 4.dp)) {
                    HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))

                    if (!task.description.isNullOrBlank()) {
                        Text(
                            text = task.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // Detailed metadata
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (!task.dueDate.isNullOrBlank()) {
                            Text(
                                text = "📅 Due: ${task.dueDate} ${task.dueTime ?: ""}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.repeatType != null) {
                            Text(
                                text = "🔁 Repeat: ${task.repeatType}${if (task.repeatType == "Weekly" && task.repeatDayOfWeek != null) " (${task.repeatDayOfWeek.take(3)})" else ""}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        if (task.setDurationEnabled && task.estimatedMinutes != null) {
                            Text(
                                text = "⏱️ Estimated Duration: ${task.estimatedMinutes} mins",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (linkedHabit != null) {
                            Text(
                                text = "🔁 Linked Habit: ${linkedHabit.name}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                        if (goal != null) {
                            Text(
                                text = "🎯 Associated Goal: ${goal.title}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Timer Control Panel
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val isTimerRunning = timerState?.isRunning == true

                            var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
                            LaunchedEffect(isTimerRunning) {
                                if (isTimerRunning) {
                                    while (true) {
                                        nowMs = System.currentTimeMillis()
                                        kotlinx.coroutines.delay(500)
                                    }
                                }
                            }

                            val timerDisplay = remember(timerState, isTimerRunning, nowMs) {
                                calculateTimerDisplay(timerState, task, nowMs)
                            }

                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Timer,
                                    contentDescription = null,
                                    tint = if (isTimerRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = timerDisplay,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTimerRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (isTimerRunning) {
                                    IconButton(onClick = onPause, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Pause, contentDescription = "Pause Timer", tint = MaterialTheme.colorScheme.primary)
                                    }
                                } else {
                                    IconButton(onClick = onStart, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.PlayArrow, contentDescription = "Start Timer", tint = MaterialTheme.colorScheme.primary)
                                    }
                                }
                                IconButton(onClick = onComplete, modifier = Modifier.size(32.dp)) {
                                    Icon(Icons.Default.Check, contentDescription = "Complete with Timer", tint = Color(0xFF4CAF50))
                                }
                                if (timerState != null && (timerState.accumulatedSeconds > 0 || timerState.isRunning)) {
                                    IconButton(onClick = onCancel, modifier = Modifier.size(32.dp)) {
                                        Icon(Icons.Default.Close, contentDescription = "Cancel Timer", tint = MaterialTheme.colorScheme.error)
                                    }
                                }
                            }
                        }
                    }

                    // Action Buttons (Edit & Delete)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onEdit, modifier = Modifier.testTag("task_edit_button_${task.id}")) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Edit")
                        }
                        TextButton(onClick = onDelete, modifier = Modifier.testTag("task_delete_button_${task.id}")) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskDialog(
    activeGoals: List<Goal>,
    activeHabits: List<Habit>,
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String?,
        priority: String,
        category: String,
        goalId: Int?,
        habitId: Int?,
        dueDate: String?,
        dueTime: String?,
        repeatType: String?,
        repeatDay: String?,
        setDurationEnabled: Boolean,
        estimatedMinutes: Int?
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("Medium") }
    // Default category to "Others" or "Other" if available
    val defaultCat = categories.firstOrNull { it.equals("Others", ignoreCase = true) || it.equals("Other", ignoreCase = true) }
        ?: categories.firstOrNull()
        ?: "Others"
    var category by remember(categories) { mutableStateOf(defaultCat) }
    var selectedGoalId by remember { mutableStateOf<Int?>(null) }
    var selectedHabitId by remember { mutableStateOf<Int?>(null) }

    // Configurable Toggles
    var deadlineEnabled by remember { mutableStateOf(false) }
    var dueDateText by remember { mutableStateOf("") }
    var dueTimeText by remember { mutableStateOf("17:00") }

    var repeatEnabled by remember { mutableStateOf(false) }
    var repeatType by remember { mutableStateOf("Daily") }
    var selectedWeeklyDays by remember { mutableStateOf(setOf("Monday")) }

    var setDurationEnabled by remember { mutableStateOf(false) }
    var estimatedMinutesText by remember { mutableStateOf("30") }

    var categoryExpanded by remember { mutableStateOf(false) }
    var goalExpanded by remember { mutableStateOf(false) }
    var habitExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Task") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Task Title") },
                        modifier = Modifier.fillMaxWidth().testTag("add_task_title_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("add_task_desc_input")
                    )
                }

                item {
                    Text("Priority Level:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Low", "Medium", "High", "Urgent").forEach { p ->
                            FilterChip(
                                selected = priority == p,
                                onClick = { priority = p },
                                label = { Text(p, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                // Category Selector (Defaults to Others)
                item {
                    ExposedDropdownMenuBox(
                        expanded = categoryExpanded,
                        onExpandedChange = { categoryExpanded = !categoryExpanded }
                    ) {
                        OutlinedTextField(
                            value = category,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false }
                        ) {
                            categories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat) },
                                    onClick = {
                                        category = cat
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Assign to Habit (Optional)
                item {
                    ExposedDropdownMenuBox(
                        expanded = habitExpanded,
                        onExpandedChange = { habitExpanded = !habitExpanded }
                    ) {
                        val selectedHabitName = activeHabits.find { it.id == selectedHabitId }?.name ?: "None"
                        OutlinedTextField(
                            value = selectedHabitName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assign to Habit (Optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = habitExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = habitExpanded,
                            onDismissRequest = { habitExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    selectedHabitId = null
                                    habitExpanded = false
                                }
                            )
                            activeHabits.forEach { habit ->
                                DropdownMenuItem(
                                    text = { Text("🔁 ${habit.name}") },
                                    onClick = {
                                        selectedHabitId = habit.id
                                        // Auto align category if habit has custom category
                                        if (habit.category.isNotBlank() && categories.contains(habit.category)) {
                                            category = habit.category
                                        }
                                        habitExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Assign to Goal (Optional)
                item {
                    ExposedDropdownMenuBox(
                        expanded = goalExpanded,
                        onExpandedChange = { goalExpanded = !goalExpanded }
                    ) {
                        val selectedGoalName = activeGoals.find { it.id == selectedGoalId }?.title ?: "None"
                        OutlinedTextField(
                            value = selectedGoalName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assign to Goal (Optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = goalExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = goalExpanded,
                            onDismissRequest = { goalExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    selectedGoalId = null
                                    goalExpanded = false
                                }
                            )
                            activeGoals.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text(g.title) },
                                    onClick = {
                                        selectedGoalId = g.id
                                        goalExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // 3 Configurable Toggles
                // 1. Deadline Toggle
                item {
                    Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Set Deadline", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = deadlineEnabled, onCheckedChange = { deadlineEnabled = it })
                            }
                            if (deadlineEnabled) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Quick Select:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    FilterChip(
                                        selected = dueDateText == DeadlineUtils.getTodayISO() && dueTimeText == "23:59",
                                        onClick = {
                                            dueDateText = DeadlineUtils.getTodayISO()
                                            dueTimeText = "23:59"
                                        },
                                        label = { Text("Today (23:59)", fontSize = 11.sp) },
                                        modifier = Modifier.testTag("today_quick_select")
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                val context = LocalContext.current
                                val calendar = Calendar.getInstance()
                                val datePickerDialog = remember {
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            dueDateText = String.format(Locale.getDefault(), "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                                        },
                                        calendar.get(Calendar.YEAR),
                                        calendar.get(Calendar.MONTH),
                                        calendar.get(Calendar.DAY_OF_MONTH)
                                    )
                                }
                                val timePickerDialog = remember {
                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            dueTimeText = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute)
                                        },
                                        23, 59, true
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = { datePickerDialog.show() },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.weight(1f).testTag("add_task_date_picker_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    text = if (dueDateText.isNotBlank()) dueDateText else "Select Date",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (dueDateText.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                                )
                                            }
                                            Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Surface(
                                        onClick = { timePickerDialog.show() },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.weight(1f).testTag("add_task_time_picker_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    text = if (dueTimeText.isNotBlank()) dueTimeText else "Select Time",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (dueTimeText.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                                )
                                            }
                                            Icon(Icons.Default.Schedule, contentDescription = "Pick Time", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 2. Repeat Task Toggle
                item {
                    Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Repeat Task", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = repeatEnabled, onCheckedChange = { repeatEnabled = it })
                            }
                            if (repeatEnabled) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Daily", "Weekly").forEach { rt ->
                                        FilterChip(
                                            selected = repeatType == rt,
                                            onClick = { repeatType = rt },
                                            label = { Text(rt, fontSize = 12.sp) }
                                        )
                                    }
                                }

                                if (repeatType == "Weekly") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("Select Repeat Days:", style = MaterialTheme.typography.labelSmall)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
                                        items(days) { day ->
                                            val isSelected = selectedWeeklyDays.contains(day)
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    selectedWeeklyDays = if (isSelected) {
                                                        if (selectedWeeklyDays.size > 1) selectedWeeklyDays - day else selectedWeeklyDays
                                                    } else {
                                                        selectedWeeklyDays + day
                                                    }
                                                },
                                                label = { Text(day.take(3), fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // 3. Set Duration Toggle
                item {
                    Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Set Expected Duration", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = setDurationEnabled, onCheckedChange = { setDurationEnabled = it })
                            }
                            if (setDurationEnabled) {
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedTextField(
                                    value = estimatedMinutesText,
                                    onValueChange = { estimatedMinutesText = it },
                                    label = { Text("Duration (Minutes)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title,
                        description.ifBlank { null },
                        priority,
                        category,
                        selectedGoalId,
                        selectedHabitId,
                        if (deadlineEnabled) dueDateText.ifBlank { null } else null,
                        if (deadlineEnabled) dueTimeText.ifBlank { null } else null,
                        if (repeatEnabled) repeatType else null,
                        if (repeatEnabled && repeatType == "Weekly") selectedWeeklyDays.joinToString(",") else null,
                        setDurationEnabled,
                        if (setDurationEnabled) estimatedMinutesText.toIntOrNull() else null
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_task_button")
            ) {
                Text("Create Task")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditTaskDialog(
    task: Task,
    activeGoals: List<Goal>,
    activeHabits: List<Habit>,
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (updatedTask: Task) -> Unit
) {
    var title by remember { mutableStateOf(task.title) }
    var description by remember { mutableStateOf(task.description ?: "") }
    var priority by remember { mutableStateOf(task.priority.lowercase().replaceFirstChar { it.uppercase() }) }
    var category by remember { mutableStateOf(task.category) }
    var selectedGoalId by remember { mutableStateOf(task.goalId) }
    var selectedHabitId by remember { mutableStateOf(task.habitId) }

    var deadlineEnabled by remember { mutableStateOf(!task.dueDate.isNullOrBlank()) }
    var dueDateText by remember { mutableStateOf(task.dueDate ?: "") }
    var dueTimeText by remember { mutableStateOf(task.dueTime ?: "17:00") }

    var repeatEnabled by remember { mutableStateOf(task.repeatType != null) }
    var repeatType by remember { mutableStateOf(task.repeatType ?: "Daily") }
    val initialDays = remember(task.repeatDayOfWeek) {
        task.repeatDayOfWeek?.split(",")?.map { it.trim() }?.toSet() ?: setOf("Monday")
    }
    var selectedWeeklyDays by remember { mutableStateOf(initialDays) }

    var setDurationEnabled by remember { mutableStateOf(task.setDurationEnabled) }
    var estimatedMinutesText by remember { mutableStateOf((task.estimatedMinutes ?: 30).toString()) }

    var categoryExpanded by remember { mutableStateOf(false) }
    var goalExpanded by remember { mutableStateOf(false) }
    var habitExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Task") },
        text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                item {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Task Title") },
                        modifier = Modifier.fillMaxWidth().testTag("edit_task_title_input")
                    )
                }

                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("edit_task_desc_input")
                    )
                }

                item {
                    Text("Priority Level:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Low", "Medium", "High", "Urgent").forEach { p ->
                            FilterChip(
                                selected = priority.equals(p, ignoreCase = true),
                                onClick = { priority = p },
                                label = { Text(p, fontSize = 11.sp) }
                            )
                        }
                    }
                }

                item {
                    ExposedDropdownMenuBox(
                        expanded = categoryExpanded,
                        onExpandedChange = { categoryExpanded = !categoryExpanded }
                    ) {
                        OutlinedTextField(
                            value = category,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Category") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = categoryExpanded,
                            onDismissRequest = { categoryExpanded = false }
                        ) {
                            categories.forEach { cat ->
                                DropdownMenuItem(
                                    text = { Text(cat) },
                                    onClick = {
                                        category = cat
                                        categoryExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Assign to Habit (Optional)
                item {
                    ExposedDropdownMenuBox(
                        expanded = habitExpanded,
                        onExpandedChange = { habitExpanded = !habitExpanded }
                    ) {
                        val selectedHabitName = activeHabits.find { it.id == selectedHabitId }?.name ?: "None"
                        OutlinedTextField(
                            value = selectedHabitName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assign to Habit (Optional)") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = habitExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = habitExpanded,
                            onDismissRequest = { habitExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    selectedHabitId = null
                                    habitExpanded = false
                                }
                            )
                            activeHabits.forEach { habit ->
                                DropdownMenuItem(
                                    text = { Text("🔁 ${habit.name}") },
                                    onClick = {
                                        selectedHabitId = habit.id
                                        habitExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    ExposedDropdownMenuBox(
                        expanded = goalExpanded,
                        onExpandedChange = { goalExpanded = !goalExpanded }
                    ) {
                        val selectedGoalName = activeGoals.find { it.id == selectedGoalId }?.title ?: "None"
                        OutlinedTextField(
                            value = selectedGoalName,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Assign to Goal") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = goalExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = goalExpanded,
                            onDismissRequest = { goalExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None") },
                                onClick = {
                                    selectedGoalId = null
                                    goalExpanded = false
                                }
                            )
                            activeGoals.forEach { g ->
                                DropdownMenuItem(
                                    text = { Text(g.title) },
                                    onClick = {
                                        selectedGoalId = g.id
                                        goalExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Set Deadline", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = deadlineEnabled, onCheckedChange = { deadlineEnabled = it })
                            }
                            if (deadlineEnabled) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Quick Select:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    FilterChip(
                                        selected = dueDateText == DeadlineUtils.getTodayISO() && dueTimeText == "23:59",
                                        onClick = {
                                            dueDateText = DeadlineUtils.getTodayISO()
                                            dueTimeText = "23:59"
                                        },
                                        label = { Text("Today (23:59)", fontSize = 11.sp) }
                                    )
                                }

                                Spacer(modifier = Modifier.height(4.dp))
                                val context = LocalContext.current
                                val calendar = Calendar.getInstance()
                                val datePickerDialog = remember {
                                    DatePickerDialog(
                                        context,
                                        { _, year, month, dayOfMonth ->
                                            dueDateText = String.format(Locale.getDefault(), "%04d-%02d-%02d", year, month + 1, dayOfMonth)
                                        },
                                        calendar.get(Calendar.YEAR),
                                        calendar.get(Calendar.MONTH),
                                        calendar.get(Calendar.DAY_OF_MONTH)
                                    )
                                }
                                val timePickerDialog = remember {
                                    TimePickerDialog(
                                        context,
                                        { _, hourOfDay, minute ->
                                            dueTimeText = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute)
                                        },
                                        23, 59, true
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Surface(
                                        onClick = { datePickerDialog.show() },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.weight(1f).testTag("edit_task_date_picker_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    text = if (dueDateText.isNotBlank()) dueDateText else "Select Date",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (dueDateText.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                                )
                                            }
                                            Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                    Surface(
                                        onClick = { timePickerDialog.show() },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                        color = MaterialTheme.colorScheme.surface,
                                        modifier = Modifier.weight(1f).testTag("edit_task_time_picker_button")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column {
                                                Text("Time", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Text(
                                                    text = if (dueTimeText.isNotBlank()) dueTimeText else "Select Time",
                                                    style = MaterialTheme.typography.bodyMedium,
                                                    color = if (dueTimeText.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                                )
                                            }
                                            Icon(Icons.Default.Schedule, contentDescription = "Pick Time", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Repeat Task", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = repeatEnabled, onCheckedChange = { repeatEnabled = it })
                            }
                            if (repeatEnabled) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf("Daily", "Weekly").forEach { rt ->
                                        FilterChip(
                                            selected = repeatType == rt,
                                            onClick = { repeatType = rt },
                                            label = { Text(rt, fontSize = 12.sp) }
                                        )
                                    }
                                }

                                if (repeatType == "Weekly") {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text("Select Repeat Days:", style = MaterialTheme.typography.labelSmall)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
                                        items(days) { day ->
                                            val isSelected = selectedWeeklyDays.contains(day)
                                            FilterChip(
                                                selected = isSelected,
                                                onClick = {
                                                    selectedWeeklyDays = if (isSelected) {
                                                        if (selectedWeeklyDays.size > 1) selectedWeeklyDays - day else selectedWeeklyDays
                                                    } else {
                                                        selectedWeeklyDays + day
                                                    }
                                                },
                                                label = { Text(day.take(3), fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Card(shape = RoundedCornerShape(8.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Set Expected Duration", style = MaterialTheme.typography.bodyMedium)
                                Switch(checked = setDurationEnabled, onCheckedChange = { setDurationEnabled = it })
                            }
                            if (setDurationEnabled) {
                                Spacer(modifier = Modifier.height(4.dp))
                                OutlinedTextField(
                                    value = estimatedMinutesText,
                                    onValueChange = { estimatedMinutesText = it },
                                    label = { Text("Duration (Minutes)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val updated = task.copy(
                        title = title.trim(),
                        description = description.ifBlank { null },
                        priority = priority.uppercase(),
                        category = category,
                        goalId = selectedGoalId,
                        habitId = selectedHabitId,
                        dueDate = if (deadlineEnabled) dueDateText.ifBlank { null } else null,
                        dueTime = if (deadlineEnabled) dueTimeText.ifBlank { null } else null,
                        repeatType = if (repeatEnabled) repeatType else null,
                        repeatDayOfWeek = if (repeatEnabled && repeatType == "Weekly") selectedWeeklyDays.joinToString(",") else null,
                        setDurationEnabled = setDurationEnabled,
                        estimatedMinutes = if (setDurationEnabled) estimatedMinutesText.toIntOrNull() else null
                    )
                    onConfirm(updated)
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_edit_task_button")
            ) {
                Text("Save Changes")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

fun calculateTimerDisplay(timerState: TaskTimerState?, task: Task, nowMs: Long): String {
    if (timerState == null) {
        val target = task.estimatedMinutes ?: 0
        return if (target > 0) "00:00 / %02d:00".format(target) else "00:00"
    }
    var totalSeconds = timerState.accumulatedSeconds
    if (timerState.isRunning) {
        totalSeconds += (nowMs - timerState.startSystemTimeMs) / 1000
    }
    val elapsedMins = totalSeconds / 60
    val elapsedSecs = totalSeconds % 60
    val targetMins = task.estimatedMinutes ?: (timerState.targetSeconds / 60).toInt()

    return if (task.setDurationEnabled && targetMins > 0) {
        "%02d:%02d / %02d:00".format(elapsedMins, elapsedSecs, targetMins)
    } else {
        "%02d:%02d".format(elapsedMins, elapsedSecs)
    }
}
