package com.example.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Goal
import com.example.data.Task
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TasksScreen(viewModel: MainViewModel) {
    val tasks by viewModel.tasks.collectAsState(initial = emptyList())
    val goals by viewModel.goals.collectAsState(initial = emptyList())
    val taskTimers by viewModel.taskTimers.collectAsState()
    val userCategories by viewModel.userCategories.collectAsState()

    var statusFilter by remember { mutableStateOf("Uncompleted") }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var taskToEdit by remember { mutableStateOf<Task?>(null) }

    val filteredTasks = tasks.filter { task ->
        when (statusFilter) {
            "Uncompleted" -> task.status != "DONE"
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
                val filters = listOf("Uncompleted", "Completed", "All")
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
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredTasks, key = { it.id }) { task ->
                        val timerState = taskTimers[task.id]
                        val goal = goals.find { it.id == task.goalId }

                        TaskCardItem(
                            task = task,
                            goal = goal,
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
            categories = userCategories,
            onDismiss = { showAddTaskDialog = false },
            onConfirm = { title, desc, priority, category, goalId, dueDate, dueTime, repeatType, repeatDay, setDuration, estMinutes ->
                viewModel.addTask(
                    title = title,
                    description = desc,
                    priority = priority,
                    category = category,
                    goalId = goalId,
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
    timerState: TaskTimerState?,
    onStart: () -> Unit,
    onPause: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onStatusToggle: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_card_${task.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (task.status == "DONE")
                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.surface
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onStatusToggle,
                    modifier = Modifier.testTag("task_checkbox_${task.id}")
                ) {
                    Icon(
                        imageVector = if (task.status == "DONE") Icons.Default.CheckCircle else Icons.Outlined.Circle,
                        contentDescription = "Toggle status",
                        tint = if (task.status == "DONE") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (task.status == "DONE") MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        // Category Badge
                        Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.surfaceVariant) {
                            Text(
                                text = task.category,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        // Priority Badge
                        val priorityColor = when (task.priority.uppercase()) {
                            "URGENT" -> Color(0xFFFF5252)
                            "HIGH" -> Color(0xFFFF9800)
                            "MEDIUM" -> Color(0xFF4CAF50)
                            else -> Color(0xFF9E9E9E)
                        }
                        Surface(shape = RoundedCornerShape(4.dp), color = priorityColor.copy(alpha = 0.2f)) {
                            Text(
                                text = task.priority,
                                style = MaterialTheme.typography.labelSmall,
                                color = priorityColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (goal != null) {
                            Surface(shape = RoundedCornerShape(4.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                                Text(
                                    text = "🎯 ${goal.title}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }

                Row {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("task_edit_button_${task.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Task", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("task_delete_button_${task.id}")) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Task", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (!task.description.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = task.description,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 48.dp)
                )
            }

            if (!task.dueDate.isNullOrBlank() || task.setDurationEnabled || task.repeatType != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.padding(start = 48.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    if (!task.dueDate.isNullOrBlank()) {
                        Text(
                            text = "📅 Due: ${task.dueDate} ${task.dueTime ?: ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (task.repeatType != null) {
                        Text(
                            text = "🔁 Repeat: ${task.repeatType}${if (task.repeatType == "Weekly" && task.repeatDayOfWeek != null) " (${task.repeatDayOfWeek.take(3)})" else ""}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    if (task.setDurationEnabled && task.estimatedMinutes != null) {
                        Text(
                            text = "⏱️ Est: ${task.estimatedMinutes}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            // Task Timer Control UI
            Spacer(modifier = Modifier.height(12.dp))
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.fillMaxWidth().padding(start = 48.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val isTimerRunning = timerState?.isRunning == true

                    // Live Ticker loop for running timer
                    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
                    LaunchedEffect(isTimerRunning) {
                        if (isTimerRunning) {
                            while (true) {
                                nowMs = System.currentTimeMillis()
                                kotlinx.coroutines.delay(500)
                            }
                        }
                    }

                    // Timer Display Text recalculates with nowMs when running
                    val timerDisplay = remember(timerState, isTimerRunning, nowMs) {
                        calculateTimerDisplay(timerState, task, nowMs)
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (isTimerRunning) Icons.Default.Timer else Icons.Outlined.Timer,
                            contentDescription = null,
                            tint = if (isTimerRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = timerDisplay,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isTimerRunning) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!isTimerRunning) {
                            Button(
                                onClick = onStart,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("task_start_timer_${task.id}")
                            ) {
                                Text("Start", fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onPause,
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Pause", fontSize = 12.sp)
                            }
                        }

                        Button(
                            onClick = onComplete,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("task_complete_timer_${task.id}")
                        ) {
                            Text("Complete", fontSize = 12.sp)
                        }

                        if (timerState != null) {
                            TextButton(
                                onClick = onCancel,
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                            ) {
                                Text("Cancel", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun calculateTimerDisplay(timerState: TaskTimerState?, task: Task, nowMs: Long): String {
    if (timerState == null) {
        return if (task.setDurationEnabled && task.estimatedMinutes != null) "${task.estimatedMinutes}:00 remaining" else "00:00"
    }

    var totalElapsedSecs = timerState.accumulatedSeconds
    if (timerState.isRunning) {
        totalElapsedSecs += (nowMs - timerState.startSystemTimeMs) / 1000
    }

    return if (timerState.setDurationEnabled && timerState.targetSeconds > 0) {
        val remaining = timerState.targetSeconds - totalElapsedSecs
        if (remaining >= 0) {
            val mins = remaining / 60
            val secs = remaining % 60
            "%02d:%02d remaining".format(mins, secs)
        } else {
            val overtime = totalElapsedSecs - timerState.targetSeconds
            val mins = overtime / 60
            val secs = overtime % 60
            "+%02d:%02d overtime".format(mins, secs)
        }
    } else {
        val mins = totalElapsedSecs / 60
        val secs = totalElapsedSecs % 60
        "%02d:%02d elapsed".format(mins, secs)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddTaskDialog(
    activeGoals: List<Goal>,
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String?,
        priority: String,
        category: String,
        goalId: Int?,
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
    var category by remember(categories) { mutableStateOf(categories.firstOrNull() ?: "Other") }
    var selectedGoalId by remember { mutableStateOf<Int?>(null) }

    // Configurable Toggles
    var deadlineEnabled by remember { mutableStateOf(false) }
    var dueDateText by remember { mutableStateOf("") }
    var dueTimeText by remember { mutableStateOf("17:00") }

    var repeatEnabled by remember { mutableStateOf(false) }
    var repeatType by remember { mutableStateOf("Daily") }
    var repeatDay by remember { mutableStateOf("Monday") }

    var setDurationEnabled by remember { mutableStateOf(false) }
    var estimatedMinutesText by remember { mutableStateOf("30") }

    var categoryExpanded by remember { mutableStateOf(false) }
    var goalExpanded by remember { mutableStateOf(false) }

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

                // Multi-line Bulleted Description Input
                item {
                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description") },
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("add_task_desc_input")
                    )
                }

                // Priority Selection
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

                // Category Selector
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

                // Assign to Goal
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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = dueDateText,
                                        onValueChange = { dueDateText = it },
                                        label = { Text("Date (YYYY-MM-DD)") },
                                        placeholder = { Text("2026-08-10") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = dueTimeText,
                                        onValueChange = { dueTimeText = it },
                                        label = { Text("Time (HH:MM)") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // 2. Repeat Task Toggle (Daily or Weekly)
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
                                    Text("Day of Week:", style = MaterialTheme.typography.labelSmall)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
                                        items(days) { day ->
                                            FilterChip(
                                                selected = repeatDay == day,
                                                onClick = { repeatDay = day },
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
                        if (deadlineEnabled) dueDateText.ifBlank { null } else null,
                        if (deadlineEnabled) dueTimeText.ifBlank { null } else null,
                        if (repeatEnabled) repeatType else null,
                        if (repeatEnabled && repeatType == "Weekly") repeatDay else null,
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
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (updatedTask: Task) -> Unit
) {
    var title by remember { mutableStateOf(task.title) }
    var description by remember { mutableStateOf(task.description ?: "") }
    var priority by remember { mutableStateOf(task.priority.lowercase().replaceFirstChar { it.uppercase() }) }
    var category by remember { mutableStateOf(task.category) }
    var selectedGoalId by remember { mutableStateOf(task.goalId) }

    var deadlineEnabled by remember { mutableStateOf(!task.dueDate.isNullOrBlank()) }
    var dueDateText by remember { mutableStateOf(task.dueDate ?: "") }
    var dueTimeText by remember { mutableStateOf(task.dueTime ?: "17:00") }

    var repeatEnabled by remember { mutableStateOf(task.repeatType != null) }
    var repeatType by remember { mutableStateOf(task.repeatType ?: "Daily") }
    var repeatDay by remember { mutableStateOf(task.repeatDayOfWeek ?: "Monday") }

    var setDurationEnabled by remember { mutableStateOf(task.setDurationEnabled) }
    var estimatedMinutesText by remember { mutableStateOf((task.estimatedMinutes ?: 30).toString()) }

    var categoryExpanded by remember { mutableStateOf(false) }
    var goalExpanded by remember { mutableStateOf(false) }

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
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = dueDateText,
                                        onValueChange = { dueDateText = it },
                                        label = { Text("Date (YYYY-MM-DD)") },
                                        placeholder = { Text("2026-08-10") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = dueTimeText,
                                        onValueChange = { dueTimeText = it },
                                        label = { Text("Time (HH:MM)") },
                                        modifier = Modifier.weight(1f)
                                    )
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
                                    Text("Day of Week:", style = MaterialTheme.typography.labelSmall)
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
                                        items(days) { day ->
                                            FilterChip(
                                                selected = repeatDay == day,
                                                onClick = { repeatDay = day },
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
                        dueDate = if (deadlineEnabled) dueDateText.ifBlank { null } else null,
                        dueTime = if (deadlineEnabled) dueTimeText.ifBlank { null } else null,
                        repeatType = if (repeatEnabled) repeatType else null,
                        repeatDayOfWeek = if (repeatEnabled && repeatType == "Weekly") repeatDay else null,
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
