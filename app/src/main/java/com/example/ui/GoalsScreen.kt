package com.example.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.Goal
import com.example.data.GoalMilestone
import java.util.Calendar
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GoalsScreen(viewModel: MainViewModel) {
    val goals by viewModel.goals.collectAsState(initial = emptyList())
    val categories by viewModel.userCategories.collectAsState()
    var showAddGoalDialog by remember { mutableStateOf(false) }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddGoalDialog = true },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.testTag("add_goal_fab")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Add Goal")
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
                text = "Goals & Strategy",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Hierarchical milestones automatically sync to your Task list",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(16.dp))

            if (goals.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Default.Adjust,
                            contentDescription = null,
                            modifier = Modifier.size(64.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                        )
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "No goals defined yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(onClick = { showAddGoalDialog = true }) {
                            Text("Create Your First Goal")
                        }
                    }
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    items(goals, key = { it.id }) { goal ->
                        GoalCardItem(goal = goal, viewModel = viewModel)
                    }
                }
            }
        }
    }

    if (showAddGoalDialog) {
        AddGoalDialog(
            categories = categories,
            onDismiss = { showAddGoalDialog = false },
            onConfirm = { title, desc, type, category, targetDate ->
                viewModel.addGoal(title, desc, type, category, targetDate, "#d0bcff")
                showAddGoalDialog = false
            }
        )
    }
}

@Composable
fun GoalCardItem(goal: Goal, viewModel: MainViewModel) {
    val milestones by viewModel.getMilestonesForGoal(goal.id).collectAsState(initial = emptyList())
    var showAddMilestoneDialog by remember { mutableStateOf(false) }
    var selectedParentForNewMilestone by remember { mutableStateOf<GoalMilestone?>(null) }

    val activeIds = remember(milestones) { getActiveMilestoneIds(milestones) }
    val rootMilestones = remember(milestones) {
        milestones.filter { it.parentId == null }.sortedWith(compareBy({ it.orderIndex }, { it.id }))
    }

    val goalRelativeDeadline = remember(goal.targetDate) {
        DeadlineUtils.formatRelativeDeadline(goal.targetDate, null)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("goal_card_${goal.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = goal.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    if (!goal.description.isNullOrBlank()) {
                        Text(
                            text = goal.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(onClick = { viewModel.deleteGoal(goal.id) }) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Goal", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Progress: ${goal.progress}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    val isAchieved = goal.status == "ACHIEVED"
                    val statusColor = if (isAchieved) Color(0xFF4CAF50) else MaterialTheme.colorScheme.secondary
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = statusColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = if (isAchieved) "Achieved 🎉" else "Active",
                            style = MaterialTheme.typography.labelSmall,
                            color = statusColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }

                    // Category Tag
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = goal.category,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }

                if (goalRelativeDeadline != null) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = goalRelativeDeadline.textColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = "⏳ ${goalRelativeDeadline.displayText}",
                            style = MaterialTheme.typography.labelSmall,
                            color = goalRelativeDeadline.textColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                } else if (!goal.targetDate.isNullOrBlank()) {
                    Text(
                        text = "Target: ${goal.targetDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            LinearProgressIndicator(
                progress = { goal.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )

            // Milestones Section
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Milestones (${milestones.count { it.completed }}/${milestones.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                TextButton(onClick = {
                    selectedParentForNewMilestone = null
                    showAddMilestoneDialog = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Root Milestone")
                }
            }

            if (rootMilestones.isEmpty()) {
                Text(
                    text = "No milestones created yet. Add one to start tracking progression.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                rootMilestones.forEach { milestone ->
                    MilestoneTreeNode(
                        milestone = milestone,
                        allMilestones = milestones,
                        activeIds = activeIds,
                        depth = 0,
                        onToggle = { m, completed -> viewModel.toggleMilestone(m, completed) },
                        onDelete = { mId -> viewModel.deleteMilestone(mId, goal.id) },
                        onAddSubMilestone = { parent ->
                            selectedParentForNewMilestone = parent
                            showAddMilestoneDialog = true
                        }
                    )
                }
            }
        }
    }

    if (showAddMilestoneDialog) {
        AddMilestoneDialog(
            existingMilestones = milestones,
            initialParent = selectedParentForNewMilestone,
            onDismiss = { showAddMilestoneDialog = false },
            onConfirm = { title, desc, parentId, depType, targetDate, dueTime ->
                viewModel.addMilestone(
                    goalId = goal.id,
                    title = title,
                    description = desc,
                    parentId = parentId,
                    dependencyType = depType,
                    targetDate = targetDate,
                    dueTime = dueTime
                )
                showAddMilestoneDialog = false
            }
        )
    }
}

@Composable
fun MilestoneTreeNode(
    milestone: GoalMilestone,
    allMilestones: List<GoalMilestone>,
    activeIds: Set<Int>,
    depth: Int = 0,
    onToggle: (GoalMilestone, Boolean) -> Unit,
    onDelete: (Int) -> Unit,
    onAddSubMilestone: (GoalMilestone) -> Unit
) {
    val children = remember(allMilestones, milestone.id) {
        allMilestones.filter { it.parentId == milestone.id }.sortedWith(compareBy({ it.orderIndex }, { it.id }))
    }
    val isActive = activeIds.contains(milestone.id)
    val relativeDeadline = remember(milestone.targetDate, milestone.dueTime) {
        DeadlineUtils.formatRelativeDeadline(milestone.targetDate, milestone.dueTime)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = (depth * 16).dp, top = 4.dp, bottom = 4.dp)
    ) {
        Card(
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (milestone.completed)
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                else if (isActive)
                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                else
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
            ),
            elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = milestone.completed,
                        onCheckedChange = { onToggle(milestone, it) },
                        modifier = Modifier.testTag("milestone_checkbox_${milestone.id}")
                    )

                    Spacer(modifier = Modifier.width(6.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = milestone.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (milestone.completed) FontWeight.Normal else FontWeight.SemiBold,
                            color = if (milestone.completed) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        )

                        if (!milestone.description.isNullOrBlank()) {
                            Text(
                                text = milestone.description,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            // Status Badge
                            if (milestone.completed) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFF4CAF50).copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "Done ✓",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF4CAF50),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            } else if (isActive) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "Active ⚡ (Task Synced)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "Waiting ⏳ (Chain)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.secondary,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }

                            if (milestone.dependencyType == "SEQUENTIAL") {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer
                                ) {
                                    Text(
                                        text = "🔗 Chain",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }

                            if (relativeDeadline != null) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = relativeDeadline.textColor.copy(alpha = 0.15f)
                                ) {
                                    Text(
                                        text = "⏳ ${relativeDeadline.displayText}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = relativeDeadline.textColor,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }
                    }

                    // "+ Sub" button to quickly nest sub-milestone
                    TextButton(
                        onClick = { onAddSubMilestone(milestone) },
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                        Text("+ Sub", fontSize = 11.sp)
                    }

                    IconButton(
                        onClick = { onDelete(milestone.id) },
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Delete Milestone", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                    }
                }
            }
        }

        // Render child sub-milestones recursively
        children.forEach { child ->
            MilestoneTreeNode(
                milestone = child,
                allMilestones = allMilestones,
                activeIds = activeIds,
                depth = depth + 1,
                onToggle = onToggle,
                onDelete = onDelete,
                onAddSubMilestone = onAddSubMilestone
            )
        }
    }
}

private fun getActiveMilestoneIds(milestones: List<GoalMilestone>): Set<Int> {
    val activeIds = mutableSetOf<Int>()
    val byParent = milestones.groupBy { it.parentId }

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGoalDialog(
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, description: String?, type: String, category: String, targetDate: String?) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("LONG_TERM") }

    val defaultCat = remember(categories) {
        categories.firstOrNull { it.equals("Others", ignoreCase = true) || it.equals("Other", ignoreCase = true) }
            ?: categories.firstOrNull()
            ?: "Others"
    }
    var category by remember(categories) { mutableStateOf(defaultCat) }
    var categoryExpanded by remember { mutableStateOf(false) }

    var targetDate by remember { mutableStateOf("") }

    val context = LocalContext.current
    val calendar = Calendar.getInstance()
    val datePickerDialog = remember {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                targetDate = String.format(Locale.getDefault(), "%04d-%02d-%02d", year, month + 1, dayOfMonth)
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Goal") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal Title") },
                    modifier = Modifier.fillMaxWidth().testTag("add_goal_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )

                // Category Dropdown
                ExposedDropdownMenuBox(
                    expanded = categoryExpanded,
                    onExpandedChange = { categoryExpanded = !categoryExpanded }
                ) {
                    OutlinedTextField(
                        value = category,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Task Sync Category") },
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

                // Target Date picker
                OutlinedTextField(
                    value = targetDate,
                    onValueChange = { targetDate = it },
                    label = { Text("Target Date (YYYY-MM-DD)") },
                    trailingIcon = {
                        IconButton(onClick = { datePickerDialog.show() }) {
                            Icon(Icons.Default.CalendarToday, contentDescription = "Pick Target Date")
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, description.ifBlank { null }, type, category, targetDate.ifBlank { null }) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_goal_button")
            ) {
                Text("Create Goal")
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
fun AddMilestoneDialog(
    existingMilestones: List<GoalMilestone>,
    initialParent: GoalMilestone? = null,
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String?,
        parentId: Int?,
        dependencyType: String,
        targetDate: String?,
        dueTime: String?
    ) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedParentId by remember { mutableStateOf<Int?>(initialParent?.id) }
    var parentExpanded by remember { mutableStateOf(false) }

    var dependencyType by remember { mutableStateOf("PARALLEL") } // PARALLEL or SEQUENTIAL
    var targetDate by remember { mutableStateOf("") }
    var dueTime by remember { mutableStateOf("") }

    val context = LocalContext.current
    val calendar = Calendar.getInstance()

    val datePickerDialog = remember {
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                targetDate = String.format(Locale.getDefault(), "%04d-%02d-%02d", year, month + 1, dayOfMonth)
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
                dueTime = String.format(Locale.getDefault(), "%02d:%02d", hourOfDay, minute)
            },
            23, 59, true
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (selectedParentId != null) "Add Sub-Milestone" else "Add Milestone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Milestone Title") },
                    modifier = Modifier.fillMaxWidth().testTag("add_milestone_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description") },
                    modifier = Modifier.fillMaxWidth()
                )

                // Parent Milestone Dropdown
                ExposedDropdownMenuBox(
                    expanded = parentExpanded,
                    onExpandedChange = { parentExpanded = !parentExpanded }
                ) {
                    val parentName = existingMilestones.find { it.id == selectedParentId }?.title ?: "None (Top-Level Milestone)"
                    OutlinedTextField(
                        value = parentName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Parent Milestone") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = parentExpanded) },
                        modifier = Modifier.menuAnchor().fillMaxWidth()
                    )
                    ExposedDropdownMenu(
                        expanded = parentExpanded,
                        onDismissRequest = { parentExpanded = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("None (Top-Level Milestone)") },
                            onClick = {
                                selectedParentId = null
                                parentExpanded = false
                            }
                        )
                        existingMilestones.forEach { m ->
                            DropdownMenuItem(
                                text = { Text("📌 ${m.title}") },
                                onClick = {
                                    selectedParentId = m.id
                                    parentExpanded = false
                                }
                            )
                        }
                    }
                }

                // Execution Mode Choice
                Column {
                    Text("Execution Mode / Dependency:", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
                        FilterChip(
                            selected = dependencyType == "PARALLEL",
                            onClick = { dependencyType = "PARALLEL" },
                            label = { Text("Parallel") }
                        )
                        FilterChip(
                            selected = dependencyType == "SEQUENTIAL",
                            onClick = { dependencyType = "SEQUENTIAL" },
                            label = { Text("Sequential Chain 🔗") }
                        )
                    }
                }

                // Deadline inputs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = targetDate,
                        onValueChange = { targetDate = it },
                        label = { Text("Target Date") },
                        placeholder = { Text("YYYY-MM-DD") },
                        trailingIcon = {
                            IconButton(onClick = { datePickerDialog.show() }) {
                                Icon(Icons.Default.CalendarToday, contentDescription = "Pick Date")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = dueTime,
                        onValueChange = { dueTime = it },
                        label = { Text("Time (Optional)") },
                        placeholder = { Text("23:59") },
                        trailingIcon = {
                            IconButton(onClick = { timePickerDialog.show() }) {
                                Icon(Icons.Default.Schedule, contentDescription = "Pick Time")
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                TextButton(
                    onClick = {
                        targetDate = DeadlineUtils.getTodayISO()
                        dueTime = "23:59"
                    },
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("⚡ Set to Today (23:59)", fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        title,
                        description.ifBlank { null },
                        selectedParentId,
                        dependencyType,
                        targetDate.ifBlank { null },
                        dueTime.ifBlank { null }
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_add_milestone_button")
            ) {
                Text("Add Milestone")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
