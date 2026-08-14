package com.example.ui

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Habit
import com.example.data.HabitDayOff
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitsScreen(viewModel: MainViewModel) {
    val habits by viewModel.habits.collectAsState(initial = emptyList())
    val habitLogs by viewModel.habitLogs.collectAsState(initial = emptyList())
    val dayOffs by viewModel.dayOffs.collectAsState(initial = emptyList())
    val streaks by viewModel.streaks.collectAsState(initial = emptyList())
    val userCategories by viewModel.userCategories.collectAsState()

    val todayStr = viewModel.getTodayISO()
    val todayLogs = habitLogs.filter { it.date == todayStr }

    val globalDayOffToday = dayOffs.find { it.date == todayStr && it.habitId == null }

    var showAddDialog by remember { mutableStateOf(false) }
    var showManageCategoriesDialog by remember { mutableStateOf(false) }
    var showDayOffDialog by remember { mutableStateOf(false) }
    var selectedHabitForDayOff by remember { mutableStateOf<Habit?>(null) }
    var habitToEdit by remember { mutableStateOf<Habit?>(null) }
    var habitToDelete by remember { mutableStateOf<Habit?>(null) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_habit_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Habit")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Habits & Consistency",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Tap the checkbox to check in for today",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            selectedHabitForDayOff = null
                            showDayOffDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        colors = if (globalDayOffToday != null) ButtonDefaults.outlinedButtonColors(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                        ) else ButtonDefaults.outlinedButtonColors(),
                        modifier = Modifier.testTag("set_day_off_button")
                    ) {
                        Icon(
                            Icons.Default.BeachAccess,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = if (globalDayOffToday != null) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(if (globalDayOffToday != null) "🌴 Day Off Active" else "🌴 Day Off", fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = { showManageCategoriesDialog = true },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("manage_categories_button")
                    ) {
                        Icon(
                            Icons.Default.Category,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Categories", fontSize = 12.sp)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Global Day Off Banner if active today
            if (globalDayOffToday != null) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 12.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.4f)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Default.BeachAccess,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    text = "🌴 Today is an Excused Day Off",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Text(
                                    text = "Excuse: \"${globalDayOffToday.excuse}\" — Streaks are safe! Checking in still adds +1 to your streak.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.deleteDayOff(globalDayOffToday.id) },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Cancel Day Off",
                                tint = MaterialTheme.colorScheme.onTertiaryContainer
                            )
                        }
                    }
                }
            }

            // Sort habits: Unchecked habits on top, checked habits at bottom for today
            val sortedHabits = remember(habits, todayLogs) {
                habits.sortedBy { habit ->
                    todayLogs.any { it.habitId == habit.id }
                }
            }

            if (habits.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No habits created yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { showAddDialog = true }) {
                            Text("Create Your First Habit")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(sortedHabits, key = { it.id }) { habit ->
                        val isLoggedToday = todayLogs.any { it.habitId == habit.id }
                        val habitStreak = streaks.find { it.habitId == habit.id }
                        val habitSpecificDayOff = dayOffs.find { it.date == todayStr && it.habitId == habit.id }
                        val hasDayOffToday = globalDayOffToday != null || habitSpecificDayOff != null
                        val dayOffExcuse = habitSpecificDayOff?.excuse ?: globalDayOffToday?.excuse

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("habit_card_${habit.id}"),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (isLoggedToday) 
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.3f)
                                else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                // SINGLE CHECKBOX TOGGLE
                                Checkbox(
                                    checked = isLoggedToday,
                                    onCheckedChange = { viewModel.toggleHabitToday(habit) },
                                    modifier = Modifier.testTag("habit_checkbox_${habit.id}")
                                )

                                Spacer(modifier = Modifier.width(12.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = habit.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Text(
                                                text = habit.category,
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }

                                    if (!habit.description.isNullOrBlank()) {
                                        Text(
                                            text = habit.description,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    if (hasDayOffToday && dayOffExcuse != null) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.5f)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.BeachAccess,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.tertiary,
                                                    modifier = Modifier.size(12.dp)
                                                )
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text(
                                                    text = "Day Off: $dayOffExcuse",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onTertiaryContainer
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                        Text(
                                            text = "Target: ${habit.targetDuration} mins",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                        if (habitStreak != null && habitStreak.currentStreak > 0) {
                                            Text(
                                                text = "🔥 ${habitStreak.currentStreak} day streak",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.tertiary
                                            )
                                        }
                                    }
                                }

                                Row {
                                    IconButton(
                                        onClick = {
                                            selectedHabitForDayOff = habit
                                            showDayOffDialog = true
                                        }
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.BeachAccess,
                                            contentDescription = "Set Day Off for Habit",
                                            tint = if (hasDayOffToday) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline
                                        )
                                    }
                                    IconButton(onClick = { habitToEdit = habit }) {
                                        Icon(
                                            imageVector = Icons.Default.Edit,
                                            contentDescription = "Edit Habit",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    IconButton(onClick = { habitToDelete = habit }) {
                                        Icon(
                                            imageVector = Icons.Default.DeleteOutline,
                                            contentDescription = "Delete Habit",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (habitToDelete != null) {
        val habit = habitToDelete!!
        AlertDialog(
            onDismissRequest = { habitToDelete = null },
            title = { Text("Delete Habit?") },
            text = { Text("Are you sure you want to delete '${habit.name}'? This will delete all tracked streaks and completion history.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val id = habit.id
                        habitToDelete = null
                        viewModel.deleteHabit(id)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { habitToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }

    if (showAddDialog) {
        AddHabitDialog(
            categories = userCategories,
            onDismiss = { showAddDialog = false },
            onConfirm = { name, desc, category, duration ->
                viewModel.addHabit(name, desc, category, duration)
                showAddDialog = false
            }
        )
    }

    if (showManageCategoriesDialog) {
        ManageCategoriesDialog(
            userCategories = userCategories,
            onAddCategory = { viewModel.addCategory(it) },
            onRemoveCategory = { viewModel.removeCategory(it) },
            onRenameCategory = { oldName, newName -> viewModel.renameCategory(oldName, newName) },
            onResetCategories = { viewModel.resetCategories() },
            onDismiss = { showManageCategoriesDialog = false }
        )
    }

    if (showDayOffDialog) {
        DayOffDialog(
            habits = habits,
            existingDayOffs = dayOffs,
            initialHabit = selectedHabitForDayOff,
            onDismiss = { showDayOffDialog = false },
            onSetDayOff = { date, excuse, habitId ->
                viewModel.setDayOff(date, excuse, habitId)
                showDayOffDialog = false
            },
            onDeleteDayOff = { id ->
                viewModel.deleteDayOff(id)
            }
        )
    }

    habitToEdit?.let { habit ->
        EditHabitDialog(
            habit = habit,
            categories = userCategories,
            onDismiss = { habitToEdit = null },
            onConfirm = { updated ->
                viewModel.updateHabit(updated)
                habitToEdit = null
            }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayOffDialog(
    habits: List<Habit>,
    existingDayOffs: List<HabitDayOff>,
    initialHabit: Habit? = null,
    onDismiss: () -> Unit,
    onSetDayOff: (date: String, excuse: String, habitId: Int?) -> Unit,
    onDeleteDayOff: (Int) -> Unit
) {
    val context = LocalContext.current
    val calendar = Calendar.getInstance()

    val todayStr = remember {
        val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        sdf.format(calendar.time)
    }

    var selectedDate by remember { mutableStateOf(todayStr) }
    var excuse by remember { mutableStateOf("") }
    var selectedHabitId by remember { mutableStateOf<Int?>(initialHabit?.id) }
    var habitDropdownExpanded by remember { mutableStateOf(false) }

    val datePickerDialog = remember {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                selectedDate = String.format(Locale.getDefault(), "%04d-%02d-%02d", year, month + 1, dayOfMonth)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    val quickExcuses = listOf("Feeling unwell / Sick", "Traveling", "Family emergency", "Rest / Recovery", "Busy with exams")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.BeachAccess,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (initialHabit != null) "Day Off for ${initialHabit.name}" else "Set Habit Day Off",
                    fontWeight = FontWeight.Bold
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Setting a Day Off protects your habit streaks so missed days won't reset your progress. You can still check in on a Day Off to gain streak credit!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Date Picker
                Surface(
                    onClick = { datePickerDialog.show() },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().testTag("day_off_date_picker")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Date for Day Off", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (selectedDate == todayStr) "$selectedDate (Today)" else selectedDate,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }

                // Scope: All Habits or Specific
                ExposedDropdownMenuBox(
                    expanded = habitDropdownExpanded,
                    onExpandedChange = { habitDropdownExpanded = !habitDropdownExpanded }
                ) {
                    val habitName = habits.find { it.id == selectedHabitId }?.name ?: "All Habits (Global)"
                    OutlinedTextField(
                        value = habitName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Applies To") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = habitDropdownExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = habitDropdownExpanded,
                        onDismissRequest = { habitDropdownExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("All Habits (Global Day Off)") },
                            onClick = {
                                selectedHabitId = null
                                habitDropdownExpanded = false
                            }
                        )
                        habits.forEach { h ->
                            DropdownMenuItem(
                                text = { Text(h.name) },
                                onClick = {
                                    selectedHabitId = h.id
                                    habitDropdownExpanded = false
                                }
                            )
                        }
                    }
                }

                // Excuse Input (Mandatory)
                OutlinedTextField(
                    value = excuse,
                    onValueChange = { excuse = it },
                    label = { Text("Excuse / Reason (Required)") },
                    placeholder = { Text("Reason for day off") },
                    modifier = Modifier.fillMaxWidth().testTag("day_off_excuse_input")
                )

                // Quick Excuse Chips
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    items(quickExcuses) { suggestion ->
                        SuggestionChip(
                            onClick = { excuse = suggestion },
                            label = { Text(suggestion, fontSize = 11.sp) }
                        )
                    }
                }

                // List existing scheduled day offs
                if (existingDayOffs.isNotEmpty()) {
                    Divider()
                    Text("Scheduled Day Offs:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        existingDayOffs.take(3).forEach { dayOff ->
                            val targetLabel = habits.find { it.id == dayOff.habitId }?.name ?: "All Habits"
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${dayOff.date} • $targetLabel", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    Text("\"${dayOff.excuse}\"", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = { onDeleteDayOff(dayOff.id) },
                                    modifier = Modifier.size(24.dp)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Day Off", modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSetDayOff(selectedDate, excuse, selectedHabitId) },
                enabled = excuse.isNotBlank(),
                modifier = Modifier.testTag("confirm_set_day_off_button")
            ) {
                Text("Confirm Day Off")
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
fun ManageCategoriesDialog(
    userCategories: List<String>,
    onAddCategory: (String) -> Unit,
    onRemoveCategory: (String) -> Unit,
    onRenameCategory: (oldName: String, newName: String) -> Unit,
    onResetCategories: () -> Unit,
    onDismiss: () -> Unit
) {
    var newCategoryText by remember { mutableStateOf("") }
    var editingCategoryName by remember { mutableStateOf<String?>(null) }
    var editInputText by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Manage Categories", fontWeight = FontWeight.Bold)
                IconButton(onClick = onResetCategories) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = "Reset Categories",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Add, remove, or edit custom life categories (Health, Mind, Work, etc.) for Habits & Tasks.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Add Category Input Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newCategoryText,
                        onValueChange = { newCategoryText = it },
                        placeholder = { Text("Category name") },
                        label = { Text("New Category") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("add_category_input")
                    )
                    Button(
                        onClick = {
                            if (newCategoryText.isNotBlank()) {
                                onAddCategory(newCategoryText.trim())
                                newCategoryText = ""
                            }
                        },
                        enabled = newCategoryText.isNotBlank(),
                        modifier = Modifier.testTag("add_category_button")
                    ) {
                        Text("Add")
                    }
                }

                HorizontalDivider()

                // Current Categories List
                Text(
                    text = "Active Categories (${userCategories.size}):",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )

                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 220.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(userCategories, key = { it }) { cat ->
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                if (editingCategoryName == cat) {
                                    OutlinedTextField(
                                        value = editInputText,
                                        onValueChange = { editInputText = it },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        if (editInputText.isNotBlank()) {
                                            onRenameCategory(cat, editInputText.trim())
                                            editingCategoryName = null
                                        }
                                    }) {
                                        Icon(Icons.Default.Check, contentDescription = "Save Rename")
                                    }
                                    IconButton(onClick = { editingCategoryName = null }) {
                                        Icon(Icons.Default.Close, contentDescription = "Cancel")
                                    }
                                } else {
                                    val isDefaultOther = cat.equals("Other", ignoreCase = true)
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(
                                            text = cat,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium
                                        )
                                        if (isDefaultOther) {
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Surface(
                                                color = MaterialTheme.colorScheme.primaryContainer,
                                                shape = RoundedCornerShape(4.dp)
                                            ) {
                                                Text(
                                                    text = "Default",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                    if (!isDefaultOther) {
                                        IconButton(onClick = {
                                            editingCategoryName = cat
                                            editInputText = cat
                                        }) {
                                            Icon(
                                                Icons.Default.Edit,
                                                contentDescription = "Rename",
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                        IconButton(
                                            onClick = { onRemoveCategory(cat) },
                                            enabled = userCategories.size > 1
                                        ) {
                                            Icon(
                                                Icons.Default.Delete,
                                                contentDescription = "Delete",
                                                tint = MaterialTheme.colorScheme.error,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier.testTag("close_manage_categories")
            ) {
                Text("Done")
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddHabitDialog(
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (name: String, description: String?, category: String, duration: Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedCategory by remember(categories) { mutableStateOf(categories.firstOrNull() ?: "Other") }
    var durationText by remember { mutableStateOf("30") }
    var categoryExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Habit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Habit Name") },
                    modifier = Modifier.fillMaxWidth().testTag("add_habit_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description / Strategy") },
                    modifier = Modifier.fillMaxWidth().testTag("add_habit_desc_input")
                )

                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("add_habit_category_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category) },
                                onClick = {
                                    selectedCategory = category
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it },
                    label = { Text("Target Duration (Minutes)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("add_habit_duration_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val duration = durationText.toIntOrNull() ?: 30
                    onConfirm(name, description.ifBlank { null }, selectedCategory, duration)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_habit_button")
            ) {
                Text("Create Habit")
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
fun EditHabitDialog(
    habit: Habit,
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (updatedHabit: Habit) -> Unit
) {
    var name by remember { mutableStateOf(habit.name) }
    var description by remember { mutableStateOf(habit.description ?: "") }
    var selectedCategory by remember { mutableStateOf(habit.category) }
    var durationText by remember { mutableStateOf(habit.targetDuration.toString()) }
    var categoryExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Habit") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Habit Name") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_habit_name_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_habit_desc_input")
                )

                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedCategory,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = categoryExpanded) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("edit_habit_category_dropdown")
                    )
                    ExposedDropdownMenu(
                        expanded = categoryExpanded,
                        onDismissRequest = { categoryExpanded = false }
                    ) {
                        categories.forEach { category ->
                            DropdownMenuItem(
                                text = { Text(category) },
                                onClick = {
                                    selectedCategory = category
                                    categoryExpanded = false
                                }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = durationText,
                    onValueChange = { durationText = it },
                    label = { Text("Target Duration (Minutes)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth().testTag("edit_habit_duration_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val duration = durationText.toIntOrNull() ?: 30
                    val updated = habit.copy(
                        name = name.trim(),
                        description = description.ifBlank { null },
                        category = selectedCategory,
                        targetDuration = duration,
                        baselineDuration = maxOf(5, duration / 3)
                    )
                    onConfirm(updated)
                },
                enabled = name.isNotBlank(),
                modifier = Modifier.testTag("confirm_edit_habit_button")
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
