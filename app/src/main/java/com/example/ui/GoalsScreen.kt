package com.example.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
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
    val aiPlanState by viewModel.aiGoalPlanState.collectAsState()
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

    // AI Planning Loading Modal
    if (aiPlanState is AiPlanState.Loading) {
        AlertDialog(
            onDismissRequest = {},
            confirmButton = {},
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                    Spacer(modifier = Modifier.width(12.dp))
                    Text("AI is Planning Your Goal...", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Text("Analyzing goal title & description, structuring major milestones, and breaking them down into sequential action steps...")
            }
        )
    }

    // AI Planning Error Modal
    if (aiPlanState is AiPlanState.Error) {
        val errorMsg = (aiPlanState as AiPlanState.Error).message
        AlertDialog(
            onDismissRequest = { viewModel.clearAiPlanState() },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("AI Planning Failed")
                }
            },
            text = { Text(errorMsg) },
            confirmButton = {
                Button(onClick = { viewModel.clearAiPlanState() }) {
                    Text("OK")
                }
            }
        )
    }

    if (showAddGoalDialog) {
        AddGoalDialog(
            categories = categories,
            onDismiss = { showAddGoalDialog = false },
            onConfirm = { title, desc, type, category, targetDate ->
                viewModel.addGoal(title, desc, type, category, targetDate, "#d0bcff")
                showAddGoalDialog = false
            },
            onPlanWithAi = { title, desc, type, category, targetDate ->
                showAddGoalDialog = false
                viewModel.planGoalWithAI(
                    title = title,
                    description = desc,
                    type = type,
                    category = category,
                    targetDate = targetDate
                )
            }
        )
    }
}

@Composable
fun GoalCardItem(goal: Goal, viewModel: MainViewModel) {
    val milestones by viewModel.getMilestonesForGoal(goal.id).collectAsState(initial = emptyList())
    val categories by viewModel.userCategories.collectAsState()
    var showAddMilestoneDialog by remember { mutableStateOf(false) }
    var selectedParentForNewMilestone by remember { mutableStateOf<GoalMilestone?>(null) }
    var editingStep by remember { mutableStateOf<GoalMilestone?>(null) }
    var showDeleteGoalDialog by remember { mutableStateOf(false) }
    var showEditGoalDialog by remember { mutableStateOf(false) }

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

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showEditGoalDialog = true },
                        modifier = Modifier.testTag("edit_goal_button_${goal.id}")
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = "Edit Goal", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(
                        onClick = { showDeleteGoalDialog = true },
                        modifier = Modifier.testTag("delete_goal_button_${goal.id}")
                    ) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = "Delete Goal", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (showEditGoalDialog) {
                EditGoalDialog(
                    goal = goal,
                    categories = categories,
                    onDismiss = { showEditGoalDialog = false },
                    onConfirm = { newTitle, newDesc, newCat, newTargetDate ->
                        viewModel.editGoal(
                            goalId = goal.id,
                            title = newTitle,
                            description = newDesc,
                            category = newCat,
                            targetDate = newTargetDate
                        )
                        showEditGoalDialog = false
                    }
                )
            }

            if (showDeleteGoalDialog) {
                AlertDialog(
                    onDismissRequest = { showDeleteGoalDialog = false },
                    title = { Text("Delete Goal?") },
                    text = { Text("Are you sure you want to delete '${goal.title}'? This will also remove all tracked milestones and step progress.") },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                showDeleteGoalDialog = false
                                viewModel.deleteGoal(goal.id)
                            }
                        ) {
                            Text("Delete", color = MaterialTheme.colorScheme.error)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showDeleteGoalDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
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

            // Milestones & Steps Section
            Spacer(modifier = Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Milestones & Steps (${milestones.count { it.completed }}/${milestones.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (rootMilestones.isEmpty()) {
                        FilledTonalButton(
                            onClick = {
                                viewModel.planGoalWithAI(
                                    title = goal.title,
                                    description = goal.description,
                                    type = goal.type,
                                    category = goal.category,
                                    targetDate = goal.targetDate,
                                    existingGoalId = goal.id
                                )
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.testTag("goal_plan_ai_btn_${goal.id}")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Plan with AI", fontSize = 12.sp)
                        }
                    }
                    TextButton(onClick = {
                        selectedParentForNewMilestone = null
                        showAddMilestoneDialog = true
                    }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add Milestone")
                    }
                }
            }

            if (rootMilestones.isEmpty()) {
                Text(
                    text = "No milestones created yet. Add a milestone or step to start tracking progression.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            } else {
                rootMilestones.forEachIndexed { idx, milestone ->
                    MilestoneContainerCard(
                        milestone = milestone,
                        allMilestones = milestones,
                        activeIds = activeIds,
                        indexInParent = idx,
                        totalSiblings = rootMilestones.size,
                        onToggle = { m, completed -> viewModel.toggleMilestone(m, completed) },
                        onDelete = { mId -> viewModel.deleteMilestone(mId, goal.id) },
                        onAddStep = { parent ->
                            selectedParentForNewMilestone = parent
                            showAddMilestoneDialog = true
                        },
                        onMoveUp = { m -> viewModel.moveStepUp(m) },
                        onMoveDown = { m -> viewModel.moveStepDown(m) },
                        onEditStep = { m -> editingStep = m },
                        onStartMilestone = { m -> viewModel.startMilestone(m) },
                        onPauseMilestone = { m -> viewModel.pauseMilestone(m) },
                        onResumeMilestone = { m -> viewModel.resumeMilestone(m) }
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
            onConfirmSteps = { parentId, steps, dependsOnId, targetDate, dueTime ->
                viewModel.addStepByStepMilestones(
                    goalId = goal.id,
                    parentId = parentId,
                    steps = steps,
                    dependsOnMilestoneId = dependsOnId,
                    targetDate = targetDate,
                    dueTime = dueTime
                )
                showAddMilestoneDialog = false
            }
        )
    }

    if (editingStep != null) {
        editingStep?.let { step ->
            EditStepDialog(
                milestone = step,
                allMilestones = milestones,
                onDismiss = { editingStep = null },
                onConfirm = { title, desc, targetDate, dueTime, dependsOnId, status ->
                    viewModel.updateStepDetails(
                        milestone = step,
                        title = title,
                        description = desc,
                        targetDate = targetDate,
                        dueTime = dueTime,
                        dependsOnMilestoneId = dependsOnId,
                        status = status
                    )
                    editingStep = null
                }
            )
        }
    }
}

@Composable
fun MilestoneContainerCard(
    milestone: GoalMilestone,
    allMilestones: List<GoalMilestone>,
    activeIds: Set<Int>,
    indexInParent: Int,
    totalSiblings: Int,
    onToggle: (GoalMilestone, Boolean) -> Unit,
    onDelete: (Int) -> Unit,
    onAddStep: (GoalMilestone) -> Unit,
    onMoveUp: (GoalMilestone) -> Unit,
    onMoveDown: (GoalMilestone) -> Unit,
    onEditStep: (GoalMilestone) -> Unit,
    onStartMilestone: (GoalMilestone) -> Unit = {},
    onPauseMilestone: (GoalMilestone) -> Unit = {},
    onResumeMilestone: (GoalMilestone) -> Unit = {}
) {
    val steps = remember(allMilestones, milestone.id) {
        allMilestones.filter { it.parentId == milestone.id }.sortedWith(compareBy({ it.orderIndex }, { it.id }))
    }
    var showConfirmDeleteMilestone by remember { mutableStateOf(false) }

    val isMilestoneCompleted = milestone.completed || (steps.isNotEmpty() && steps.all { it.completed })
    val isMilestoneActive = activeIds.contains(milestone.id) && !isMilestoneCompleted
    val isMilestonePaused = milestone.status == "PAUSED"
    val isMilestoneNotStarted = milestone.status == "NOT_STARTED"

    val prereqMilestone = remember(allMilestones, milestone.dependsOnMilestoneId) {
        if (milestone.dependsOnMilestoneId != null) {
            allMilestones.find { it.id == milestone.dependsOnMilestoneId }
        } else null
    }

    // Default collapsed state: not-started, paused, or completed milestones are collapsed by default.
    // Active (IN_PROGRESS) milestones are expanded by default.
    var isExpanded by remember(milestone.id, milestone.status, isMilestoneCompleted) {
        mutableStateOf(isMilestoneActive && !isMilestonePaused && !isMilestoneNotStarted)
    }

    val relativeDeadline = remember(milestone.targetDate, milestone.dueTime) {
        DeadlineUtils.formatRelativeDeadline(milestone.targetDate, milestone.dueTime)
    }

    val completedStepCount = steps.count { it.completed }

    OutlinedCard(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(
            containerColor = when {
                isMilestoneCompleted -> Color(0xFFF7FAF7)
                isMilestonePaused -> Color(0xFFFFF8E1).copy(alpha = 0.5f)
                isMilestoneNotStarted -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.15f)
                isMilestoneActive -> MaterialTheme.colorScheme.surface
                else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.2f)
            }
        ),
        border = BorderStroke(
            width = if (isMilestoneActive && !isMilestoneCompleted && !isMilestonePaused) 1.5.dp else 1.dp,
            color = when {
                isMilestoneCompleted -> Color(0xFF81C784)
                isMilestonePaused -> Color(0xFFFFB74D)
                isMilestoneNotStarted -> MaterialTheme.colorScheme.outlineVariant
                isMilestoneActive -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .testTag("milestone_card_${milestone.id}")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Milestone Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = when {
                                isMilestoneCompleted -> Color(0xFF4CAF50)
                                isMilestonePaused -> Color(0xFFFFA000)
                                isMilestoneNotStarted -> MaterialTheme.colorScheme.surfaceVariant
                                isMilestoneActive -> MaterialTheme.colorScheme.primary
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = when {
                                isMilestoneCompleted -> Color.White
                                isMilestonePaused -> Color.White
                                isMilestoneNotStarted -> MaterialTheme.colorScheme.outline
                                isMilestoneActive -> MaterialTheme.colorScheme.onPrimary
                                else -> MaterialTheme.colorScheme.outline
                            },
                            modifier = Modifier.size(28.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = when {
                                        isMilestoneCompleted -> "✓"
                                        isMilestonePaused -> "⏸"
                                        isMilestoneNotStarted -> "⏳"
                                        else -> "📌"
                                    },
                                    fontSize = 13.sp
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Milestone ${indexInParent + 1}: ${milestone.title}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isMilestoneCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                            )

                            if (!milestone.description.isNullOrBlank()) {
                                Text(
                                    text = milestone.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Milestone Action Controls
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Manual Start / Pause / Resume controls
                        if (!isMilestoneCompleted) {
                            if (isMilestonePaused) {
                                IconButton(
                                    onClick = { onResumeMilestone(milestone) },
                                    modifier = Modifier.size(28.dp).testTag("resume_milestone_${milestone.id}")
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Resume milestone",
                                        tint = Color(0xFF388E3C),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else if (isMilestoneNotStarted) {
                                IconButton(
                                    onClick = { onStartMilestone(milestone) },
                                    modifier = Modifier.size(28.dp).testTag("start_milestone_${milestone.id}")
                                ) {
                                    Icon(
                                        Icons.Default.PlayArrow,
                                        contentDescription = "Start milestone manually",
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = { onPauseMilestone(milestone) },
                                    modifier = Modifier.size(28.dp).testTag("pause_milestone_${milestone.id}")
                                ) {
                                    Icon(
                                        Icons.Default.Pause,
                                        contentDescription = "Pause milestone",
                                        tint = Color(0xFFF57C00),
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        // Reorder Move Up
                        if (indexInParent > 0) {
                            IconButton(
                                onClick = { onMoveUp(milestone) },
                                modifier = Modifier.size(28.dp).testTag("move_up_step_${milestone.id}")
                            ) {
                                Icon(
                                    Icons.Default.ArrowUpward,
                                    contentDescription = "Move milestone up",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Reorder Move Down
                        if (indexInParent < totalSiblings - 1) {
                            IconButton(
                                onClick = { onMoveDown(milestone) },
                                modifier = Modifier.size(28.dp).testTag("move_down_step_${milestone.id}")
                            ) {
                                Icon(
                                    Icons.Default.ArrowDownward,
                                    contentDescription = "Move milestone down",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }

                        // Edit Milestone
                        IconButton(
                            onClick = { onEditStep(milestone) },
                            modifier = Modifier.size(28.dp).testTag("edit_step_${milestone.id}")
                        ) {
                            Icon(
                                Icons.Default.Edit,
                                contentDescription = "Edit milestone",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Add Step Button
                        IconButton(
                            onClick = { onAddStep(milestone) },
                            modifier = Modifier.size(28.dp).testTag("add_sub_step_${milestone.id}")
                        ) {
                            Icon(
                                Icons.Default.Add,
                                contentDescription = "Add step to milestone",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        // Delete Milestone
                        IconButton(
                            onClick = { showConfirmDeleteMilestone = true },
                            modifier = Modifier.size(28.dp).testTag("delete_step_${milestone.id}")
                        ) {
                            Icon(
                                Icons.Default.Close,
                                contentDescription = "Delete milestone",
                                tint = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.size(16.dp)
                            )
                        }

                        // Expand / Collapse Toggle Button
                        IconButton(
                            onClick = { isExpanded = !isExpanded },
                            modifier = Modifier.size(28.dp).testTag("toggle_expand_milestone_${milestone.id}")
                        ) {
                            Icon(
                                if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = if (isExpanded) "Collapse steps" else "Expand steps",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                if (showConfirmDeleteMilestone) {
                    AlertDialog(
                        onDismissRequest = { showConfirmDeleteMilestone = false },
                        title = { Text("Delete Milestone Track?") },
                        text = { Text("Are you sure you want to delete Milestone '${milestone.title}' and all its steps?") },
                        confirmButton = {
                            TextButton(
                                onClick = {
                                    showConfirmDeleteMilestone = false
                                    onDelete(milestone.id)
                                }
                            ) {
                                Text("Delete", color = MaterialTheme.colorScheme.error)
                            }
                        },
                        dismissButton = {
                            TextButton(onClick = { showConfirmDeleteMilestone = false }) {
                                Text("Cancel")
                            }
                        }
                    )
                }

                // Sub-badges row
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.padding(top = 6.dp)
                ) {
                    when {
                        isMilestoneCompleted -> {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFC8E6C9)
                            ) {
                                Text(
                                    text = "Completed Track ✓",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF1B5E20),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        isMilestonePaused -> {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFFFE082)
                            ) {
                                Text(
                                    text = "Paused ⏸ (Tasks Hidden)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFE65100),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        isMilestoneNotStarted -> {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = if (prereqMilestone != null && !prereqMilestone.completed) "Waiting for Prerequisite ⏳" else "Not Started ⏳",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        isMilestoneActive -> {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary
                            ) {
                                Text(
                                    text = "Active Track ⚡",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    if (prereqMilestone != null) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.5f)
                        ) {
                            Text(
                                text = "🔗 After: ${prereqMilestone.title}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                softWrap = false,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (steps.isNotEmpty()) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = "$completedStepCount of ${steps.size} Steps Done",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Medium,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    if (relativeDeadline != null) {
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = relativeDeadline.textColor.copy(alpha = 0.12f)
                        ) {
                            Text(
                                text = relativeDeadline.displayText,
                                style = MaterialTheme.typography.labelSmall,
                                color = relativeDeadline.textColor,
                                fontWeight = FontWeight.Medium,
                                fontSize = 10.sp,
                                softWrap = false,
                                maxLines = 1,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                // Collapsed summary preview button
                if (!isExpanded && steps.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    TextButton(
                        onClick = { isExpanded = true },
                        contentPadding = PaddingValues(horizontal = 0.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("expand_milestone_steps_btn_${milestone.id}")
                    ) {
                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Show ${steps.size} Steps ($completedStepCount completed)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            if (isExpanded) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))

                // Intra-Milestone Steps Scope Container
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (steps.isEmpty()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "No steps added yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.outline
                            )
                            TextButton(onClick = { onAddStep(milestone) }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Add First Step", fontSize = 12.sp)
                            }
                        }
                    } else {
                        steps.forEachIndexed { stepIdx, step ->
                            val isStepActive = activeIds.contains(step.id)
                            val isStepLocked = !step.completed && !isStepActive
                            val isLastStep = stepIdx == steps.size - 1

                            StepItemRow(
                                step = step,
                                stepNumber = stepIdx + 1,
                                totalStepsInMilestone = steps.size,
                                isStepActive = isStepActive,
                                isStepLocked = isStepLocked,
                                isLastStep = isLastStep,
                                onToggle = onToggle,
                                onDelete = onDelete,
                                onMoveUp = onMoveUp,
                                onMoveDown = onMoveDown,
                                onEditStep = onEditStep
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun StepItemRow(
    step: GoalMilestone,
    stepNumber: Int,
    totalStepsInMilestone: Int,
    isStepActive: Boolean,
    isStepLocked: Boolean,
    isLastStep: Boolean,
    onToggle: (GoalMilestone, Boolean) -> Unit,
    onDelete: (Int) -> Unit,
    onMoveUp: (GoalMilestone) -> Unit,
    onMoveDown: (GoalMilestone) -> Unit,
    onEditStep: (GoalMilestone) -> Unit
) {
    val relativeDeadline = remember(step.targetDate, step.dueTime) {
        DeadlineUtils.formatRelativeDeadline(step.targetDate, step.dueTime)
    }

    val lineColor = when {
        step.completed -> Color(0xFF4CAF50)
        isStepActive -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min),
        verticalAlignment = Alignment.Top
    ) {
        // Step Timeline Connector Column (Left side)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .width(32.dp)
                .fillMaxHeight()
        ) {
            // Step Circle Node
            Surface(
                shape = CircleShape,
                color = when {
                    step.completed -> Color(0xFF4CAF50)
                    isStepActive -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceVariant
                },
                border = if (isStepLocked) BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline) else null,
                contentColor = when {
                    step.completed -> Color.White
                    isStepActive -> MaterialTheme.colorScheme.onPrimary
                    else -> MaterialTheme.colorScheme.outline
                },
                modifier = Modifier
                    .padding(top = 8.dp)
                    .size(24.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    if (step.completed) {
                        Icon(
                            imageVector = Icons.Default.Check,
                            contentDescription = "Completed",
                            modifier = Modifier.size(13.dp)
                        )
                    } else if (isStepLocked) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Locked",
                            modifier = Modifier.size(11.dp)
                        )
                    } else {
                        Text(
                            text = "$stepNumber",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }

            // Intra-Milestone Vertical Line Connector ONLY (never bleeds out of parent card)
            if (!isLastStep) {
                Box(
                    modifier = Modifier
                        .width(2.dp)
                        .weight(1f)
                        .background(lineColor)
                )
            }
        }

        Spacer(modifier = Modifier.width(8.dp))

        // Step Card Body
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = when {
                step.completed -> Color(0xFFE8F5E9).copy(alpha = 0.15f)
                isStepActive -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f)
                else -> MaterialTheme.colorScheme.surface
            },
            border = BorderStroke(
                width = if (isStepActive) 1.5.dp else 1.dp,
                color = when {
                    step.completed -> Color(0xFF81C784)
                    isStepActive -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            ),
            modifier = Modifier
                .weight(1f)
                .padding(bottom = 8.dp)
                .alpha(if (isStepLocked) 0.9f else 1.0f)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = step.completed,
                    onCheckedChange = { onToggle(step, it) },
                    enabled = !isStepLocked || step.completed,
                    modifier = Modifier.testTag("milestone_checkbox_${step.id}")
                )

                Spacer(modifier = Modifier.width(4.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "(${stepNumber}) Step $stepNumber:",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (isStepActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                            softWrap = false
                        )
                        Text(
                            text = step.title,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isStepActive) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                step.completed -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f)
                                isStepLocked -> MaterialTheme.colorScheme.onSurfaceVariant
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                            textDecoration = if (step.completed) TextDecoration.LineThrough else TextDecoration.None,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                    }

                    if (!step.description.isNullOrBlank()) {
                        Text(
                            text = step.description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(top = 1.dp)
                        )
                    }

                    // Status Badges
                    @OptIn(ExperimentalLayoutApi::class)
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        when {
                            step.completed -> {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = Color(0xFFC8E6C9)
                                ) {
                                    Text(
                                        text = "Completed ✓",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF1B5E20),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            isStepActive -> {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                    contentColor = MaterialTheme.colorScheme.onPrimary
                                ) {
                                    Text(
                                        text = "Active Step 🟡",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                            else -> {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "Locked",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.outline,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.sp,
                                        softWrap = false,
                                        maxLines = 1,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        if (relativeDeadline != null) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = relativeDeadline.textColor.copy(alpha = 0.12f)
                            ) {
                                Text(
                                    text = relativeDeadline.displayText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = relativeDeadline.textColor,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 10.sp,
                                    softWrap = false,
                                    maxLines = 1,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                    }
                }

                // Action Buttons for Step
                Row(
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Reorder Step Up
                    if (stepNumber > 1) {
                        IconButton(
                            onClick = { onMoveUp(step) },
                            modifier = Modifier.size(26.dp).testTag("move_up_step_${step.id}")
                        ) {
                            Icon(
                                Icons.Default.ArrowUpward,
                                contentDescription = "Move step up",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // Reorder Step Down
                    if (stepNumber < totalStepsInMilestone) {
                        IconButton(
                            onClick = { onMoveDown(step) },
                            modifier = Modifier.size(26.dp).testTag("move_down_step_${step.id}")
                        ) {
                            Icon(
                                Icons.Default.ArrowDownward,
                                contentDescription = "Move step down",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }

                    // Edit Step
                    IconButton(
                        onClick = { onEditStep(step) },
                        modifier = Modifier.size(26.dp).testTag("edit_step_${step.id}")
                    ) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = "Edit step",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(15.dp)
                        )
                    }

                    // Delete Step
                    IconButton(
                        onClick = { onDelete(step.id) },
                        modifier = Modifier.size(26.dp).testTag("delete_step_${step.id}")
                    ) {
                        Icon(
                            Icons.Default.Close,
                            contentDescription = "Delete step",
                            tint = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(15.dp)
                        )
                    }
                }
            }
        }
    }
}

private fun getActiveMilestoneIds(milestones: List<GoalMilestone>): Set<Int> {
    val activeIds = mutableSetOf<Int>()
    val byParent = milestones.groupBy { it.parentId }
    val milestoneById = milestones.associateBy { it.id }

    val rootMilestones = byParent[null]?.sortedWith(compareBy({ it.orderIndex }, { it.id })) ?: emptyList()

    for (milestone in rootMilestones) {
        val isPrereqMet = milestone.dependsOnMilestoneId == null ||
                milestoneById[milestone.dependsOnMilestoneId]?.completed == true

        val isRootActive = (milestone.status == "IN_PROGRESS" && isPrereqMet) ||
                (milestone.status != "PAUSED" && milestone.status != "NOT_STARTED" && isPrereqMet)

        if (isRootActive || milestone.completed) {
            activeIds.add(milestone.id)

            if (isRootActive && !milestone.completed) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditGoalDialog(
    goal: Goal,
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, description: String?, category: String, targetDate: String?) -> Unit
) {
    var title by remember { mutableStateOf(goal.title) }
    var description by remember { mutableStateOf(goal.description ?: "") }
    var category by remember { mutableStateOf(goal.category) }
    var categoryExpanded by remember { mutableStateOf(false) }
    var targetDate by remember { mutableStateOf(goal.targetDate ?: "") }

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
        title = { Text("Edit Goal", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Goal Title") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_goal_title_input")
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)") },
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
                Text("Target Date (Optional):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Surface(
                    onClick = { datePickerDialog.show() },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().testTag("edit_goal_date_picker_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Target Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (targetDate.isNotBlank()) targetDate else "Select Target Date",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (targetDate.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                            )
                        }
                        Icon(Icons.Default.CalendarToday, contentDescription = "Pick Target Date", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, description.ifBlank { null }, category, targetDate.ifBlank { null }) },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_edit_goal_button")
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddGoalDialog(
    categories: List<String>,
    onDismiss: () -> Unit,
    onConfirm: (title: String, description: String?, type: String, category: String, targetDate: String?) -> Unit,
    onPlanWithAi: (title: String, description: String?, type: String, category: String, targetDate: String?) -> Unit = { _, _, _, _, _ -> }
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
                    label = { Text("Description (Optional)") },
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
                Text("Target Date (Optional):", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

                Surface(
                    onClick = { datePickerDialog.show() },
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    color = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxWidth().testTag("add_goal_date_picker_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("Target Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                text = if (targetDate.isNotBlank()) targetDate else "Select Target Date",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (targetDate.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                            )
                        }
                        Icon(Icons.Default.CalendarToday, contentDescription = "Pick Target Date", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    }
                }
            }
        },
        confirmButton = {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilledTonalButton(
                    onClick = {
                        onPlanWithAi(title, description.ifBlank { null }, type, category, targetDate.ifBlank { null })
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.testTag("plan_goal_with_ai_button")
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Plan with AI")
                }

                Button(
                    onClick = { onConfirm(title, description.ifBlank { null }, type, category, targetDate.ifBlank { null }) },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.testTag("confirm_add_goal_button")
                ) {
                    Text("Create Goal")
                }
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
    onConfirmSteps: (
        parentId: Int?,
        steps: List<Pair<String, String?>>,
        dependsOnMilestoneId: Int?,
        targetDate: String?,
        dueTime: String?
    ) -> Unit
) {
    val selectedParentId = initialParent?.id

    val existingSiblingsCount = remember(existingMilestones, selectedParentId) {
        existingMilestones.count { it.parentId == selectedParentId }
    }

    val rootMilestones = remember(existingMilestones) {
        existingMilestones.filter { it.parentId == null }
    }

    var stepInputs by remember {
        mutableStateOf(listOf(Pair("", "")))
    }

    var selectedPrereqId by remember { mutableStateOf<Int?>(null) }
    var prereqDropdownExpanded by remember { mutableStateOf(false) }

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

    val parentMilestone = existingMilestones.find { it.id == selectedParentId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (parentMilestone != null) "Add Step to '${parentMilestone.title}'" else "Create New Milestone",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Prerequisite selection when creating a root milestone
                if (parentMilestone == null && rootMilestones.isNotEmpty()) {
                    Text(
                        text = "Milestone Dependencies",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    ExposedDropdownMenuBox(
                        expanded = prereqDropdownExpanded,
                        onExpandedChange = { prereqDropdownExpanded = !prereqDropdownExpanded }
                    ) {
                        val currentPrereqTitle = rootMilestones.find { it.id == selectedPrereqId }?.title
                            ?: "None (Start immediately / Phase 1)"
                        OutlinedTextField(
                            value = currentPrereqTitle,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Start After Milestone") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = prereqDropdownExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = prereqDropdownExpanded,
                            onDismissRequest = { prereqDropdownExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("None (Start immediately / Phase 1)") },
                                onClick = {
                                    selectedPrereqId = null
                                    prereqDropdownExpanded = false
                                }
                            )
                            rootMilestones.forEach { rm ->
                                DropdownMenuItem(
                                    text = { Text("After: ${rm.title}") },
                                    onClick = {
                                        selectedPrereqId = rm.id
                                        prereqDropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Step / Milestone Inputs List
                stepInputs.forEachIndexed { index, (stepTitle, stepDesc) ->
                    val itemNumber = existingSiblingsCount + index + 1
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (parentMilestone == null) "Milestone $itemNumber" else "Step $itemNumber",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (stepInputs.size > 1) {
                                    IconButton(
                                        onClick = {
                                            stepInputs = stepInputs.toMutableList().apply { removeAt(index) }
                                        },
                                        modifier = Modifier.size(24.dp)
                                    ) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove input", tint = MaterialTheme.colorScheme.outline)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = stepTitle,
                                onValueChange = { newTitle ->
                                    stepInputs = stepInputs.toMutableList().apply {
                                        this[index] = Pair(newTitle, stepDesc)
                                    }
                                },
                                label = {
                                    Text(
                                        if (parentMilestone == null) {
                                            if (stepInputs.size > 1 || existingSiblingsCount > 0) "Milestone $itemNumber Title" else "Milestone Title"
                                        } else {
                                            "Step $itemNumber Title"
                                        }
                                    )
                                },
                                modifier = Modifier.fillMaxWidth().testTag("add_milestone_title_input_${index}")
                            )

                            OutlinedTextField(
                                value = stepDesc,
                                onValueChange = { newDesc ->
                                    stepInputs = stepInputs.toMutableList().apply {
                                        this[index] = Pair(stepTitle, newDesc)
                                    }
                                },
                                label = { Text("Description (Optional)") },
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                }

                // Add Item Button
                val nextNumber = existingSiblingsCount + stepInputs.size + 1
                OutlinedButton(
                    onClick = {
                        stepInputs = stepInputs + Pair("", "")
                    },
                    modifier = Modifier.fillMaxWidth().testTag("add_another_step_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        if (parentMilestone == null) "Add Another Milestone (Milestone $nextNumber)" else "Add Next Step (Step $nextNumber)"
                    )
                }

                // Deadline inputs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { datePickerDialog.show() },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f).testTag("milestone_date_picker_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Target Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (targetDate.isNotBlank()) targetDate else "Select Date",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (targetDate.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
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
                        modifier = Modifier.weight(1f).testTag("milestone_time_picker_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Time (Optional)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (dueTime.isNotBlank()) dueTime else "Select Time",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (dueTime.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                )
                            }
                            Icon(Icons.Default.Schedule, contentDescription = "Pick Time", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirmSteps(
                        selectedParentId,
                        stepInputs,
                        selectedPrereqId,
                        targetDate.ifBlank { null },
                        dueTime.ifBlank { null }
                    )
                },
                enabled = stepInputs.any { it.first.isNotBlank() },
                modifier = Modifier.testTag("confirm_add_milestone_button")
            ) {
                Text(
                    if (parentMilestone == null) {
                        if (stepInputs.size > 1) "Create ${stepInputs.size} Milestones" else "Create Milestone"
                    } else {
                        if (stepInputs.size > 1) "Save ${stepInputs.size} Steps" else "Add Step"
                    }
                )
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
fun EditStepDialog(
    milestone: GoalMilestone,
    allMilestones: List<GoalMilestone> = emptyList(),
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String?,
        targetDate: String?,
        dueTime: String?,
        dependsOnMilestoneId: Int?,
        status: String
    ) -> Unit
) {
    val isRoot = milestone.parentId == null
    val otherRootMilestones = remember(allMilestones, milestone.id) {
        allMilestones.filter { it.parentId == null && it.id != milestone.id }
    }

    var title by remember { mutableStateOf(milestone.title) }
    var description by remember { mutableStateOf(milestone.description ?: "") }
    var targetDate by remember { mutableStateOf(milestone.targetDate ?: "") }
    var dueTime by remember { mutableStateOf(milestone.dueTime ?: "") }
    var selectedPrereqId by remember { mutableStateOf(milestone.dependsOnMilestoneId) }
    var selectedStatus by remember { mutableStateOf(milestone.status) }

    var prereqDropdownExpanded by remember { mutableStateOf(false) }
    var statusDropdownExpanded by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val calendar = Calendar.getInstance()

    val datePickerDialog = DatePickerDialog(
        context,
        { _, year, month, dayOfMonth ->
            targetDate = String.format("%04d-%02d-%02d", year, month + 1, dayOfMonth)
        },
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH),
        calendar.get(Calendar.DAY_OF_MONTH)
    )

    val timePickerDialog = TimePickerDialog(
        context,
        { _, hourOfDay, minute ->
            dueTime = String.format("%02d:%02d", hourOfDay, minute)
        },
        calendar.get(Calendar.HOUR_OF_DAY),
        calendar.get(Calendar.MINUTE),
        true
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (isRoot) "Edit Milestone" else "Edit Step",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isRoot) "Milestone Title" else "Step Title") },
                    modifier = Modifier.fillMaxWidth().testTag("edit_step_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Description (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (isRoot) {
                    // Status selector
                    ExposedDropdownMenuBox(
                        expanded = statusDropdownExpanded,
                        onExpandedChange = { statusDropdownExpanded = !statusDropdownExpanded }
                    ) {
                        val statusLabel = when (selectedStatus) {
                            "IN_PROGRESS" -> "Active (In Progress)"
                            "PAUSED" -> "Paused (Hide from Tasks)"
                            "NOT_STARTED" -> "Not Started (Waiting)"
                            "COMPLETED" -> "Completed"
                            else -> selectedStatus
                        }
                        OutlinedTextField(
                            value = statusLabel,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Milestone Status") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusDropdownExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = statusDropdownExpanded,
                            onDismissRequest = { statusDropdownExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Active (In Progress)") },
                                onClick = {
                                    selectedStatus = "IN_PROGRESS"
                                    statusDropdownExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Paused (Hide from Tasks)") },
                                onClick = {
                                    selectedStatus = "PAUSED"
                                    statusDropdownExpanded = false
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Not Started (Waiting)") },
                                onClick = {
                                    selectedStatus = "NOT_STARTED"
                                    statusDropdownExpanded = false
                                }
                            )
                        }
                    }

                    // Prerequisite selection
                    if (otherRootMilestones.isNotEmpty()) {
                        ExposedDropdownMenuBox(
                            expanded = prereqDropdownExpanded,
                            onExpandedChange = { prereqDropdownExpanded = !prereqDropdownExpanded }
                        ) {
                            val prereqLabel = otherRootMilestones.find { it.id == selectedPrereqId }?.title
                                ?: "None (Start immediately)"
                            OutlinedTextField(
                                value = prereqLabel,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Start After Milestone") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = prereqDropdownExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(
                                expanded = prereqDropdownExpanded,
                                onDismissRequest = { prereqDropdownExpanded = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("None (Start immediately)") },
                                    onClick = {
                                        selectedPrereqId = null
                                        prereqDropdownExpanded = false
                                    }
                                )
                                otherRootMilestones.forEach { rm ->
                                    DropdownMenuItem(
                                        text = { Text("After: ${rm.title}") },
                                        onClick = {
                                            selectedPrereqId = rm.id
                                            prereqDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Deadline inputs
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = { datePickerDialog.show() },
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f).testTag("edit_step_date_picker_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Target Date", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (targetDate.isNotBlank()) targetDate else "Select Date",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (targetDate.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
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
                        modifier = Modifier.weight(1f).testTag("edit_step_time_picker_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text("Time (Optional)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(
                                    text = if (dueTime.isNotBlank()) dueTime else "Select Time",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (dueTime.isNotBlank()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline
                                )
                            }
                            Icon(Icons.Default.Schedule, contentDescription = "Pick Time", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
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
                        targetDate.ifBlank { null },
                        dueTime.ifBlank { null },
                        selectedPrereqId,
                        selectedStatus
                    )
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("confirm_edit_step_button")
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
