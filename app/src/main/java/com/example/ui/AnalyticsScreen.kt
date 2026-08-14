package com.example.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.*
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.cos
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(viewModel: MainViewModel) {
    val tasks by viewModel.tasks.collectAsState(initial = emptyList())
    val habitLogs by viewModel.habitLogs.collectAsState(initial = emptyList())
    val habits by viewModel.habits.collectAsState(initial = emptyList())
    val journals by viewModel.journals.collectAsState(initial = emptyList())
    val streaks by viewModel.streaks.collectAsState(initial = emptyList())
    val aiState by viewModel.aiAnalysisState.collectAsState()
    val geminiApiKey by viewModel.userGeminiApiKey.collectAsState()
    val userAiLanguage by viewModel.userAiLanguage.collectAsState()
    val userAiMode by viewModel.userAiMode.collectAsState()
    val userCategories by viewModel.userCategories.collectAsState()

    val uriHandler = LocalUriHandler.current

    var apiKeyInput by remember(geminiApiKey) { mutableStateOf(geminiApiKey) }
    var showApiKeySecret by remember { mutableStateOf(false) }
    var isApiKeySetupExpanded by remember(geminiApiKey) { mutableStateOf(geminiApiKey.isBlank()) }
    var languageDropdownExpanded by remember { mutableStateOf(false) }

    // 30-day calculations
    val cal = Calendar.getInstance()
    cal.add(Calendar.DAY_OF_YEAR, -30)
    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val fromDate = sdf.format(cal.time)

    val recentTasks = tasks.filter { it.status == "DONE" && (it.completedAt ?: "") >= fromDate }
    val totalTasks30Days = tasks.filter { (it.createdAt ?: "") >= fromDate }
    val recentLogs = habitLogs.filter { it.date >= fromDate }
    val recentJournals = journals.filter { it.date >= fromDate }.sortedBy { it.date }

    // Consistency score calculation (% of days active since user started, up to 30 days)
    val allActivityDates = (habitLogs.map { it.date } +
            tasks.mapNotNull { it.createdAt?.take(10) } +
            tasks.mapNotNull { it.completedAt?.take(10) } +
            journals.map { it.date }).filter { it.isNotBlank() }

    val earliestDateStr = allActivityDates.minOrNull() ?: viewModel.getTodayISO()
    val evaluatedDays = try {
        val parsed = sdf.parse(earliestDateStr)
        if (parsed != null) {
            val diffMs = Date().time - parsed.time
            val diffDays = (diffMs / (1000 * 60 * 60 * 24)).toInt() + 1
            diffDays.coerceIn(1, 30)
        } else {
            30
        }
    } catch (e: Exception) {
        30
    }

    val activeDays = (recentLogs.map { it.date } + recentTasks.mapNotNull { it.completedAt?.take(10) }).toSet().size
    val consistencyScore = ((activeDays.toFloat() / evaluatedDays.toFloat()) * 100).coerceIn(0f, 100f).roundToInt()

    // Dynamic Radar Axes based on user categories (excluding 'Other' and 'Others' from spider web chart)
    val filteredCategories = userCategories.filter {
        !it.equals("Other", ignoreCase = true) && !it.equals("Others", ignoreCase = true)
    }
    val radarAxes = if (filteredCategories.isNotEmpty()) filteredCategories else listOf("Health", "Mind", "Work", "Social", "Finance")

    val categoryPointsMap = remember(recentTasks, recentLogs, habits) {
        calculateCategoryPoints(habits = habits, habitLogs = recentLogs, completedTasks = recentTasks)
    }

    val axisValues = remember(radarAxes, categoryPointsMap) {
        radarAxes.map { category ->
            categoryPointsMap.entries
                .filter { it.key.equals(category, ignoreCase = true) }
                .sumOf { it.value }
                .toFloat()
        }
    }

    val maxVal = maxOf(1.0f, axisValues.maxOrNull() ?: 1.0f)
    val normalizedScores = axisValues.map { (it / maxVal).coerceIn(0.1f, 1f) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Text(
                text = "Analytics & Intelligence",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "Short & Beautiful Performance Overview",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // --- Summary KPI Metric Cards ---
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Consistency Score Card
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Consistency",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$consistencyScore%",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = if (consistencyScore >= 75) "🔥 High Routine" else "⚡ Active Build",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }

                // Completion Rate Card
                val taskDoneCount = tasks.count { it.status == "DONE" }
                val taskTotal = tasks.size
                val taskPercent = if (taskTotal > 0) ((taskDoneCount.toFloat() / taskTotal) * 100).toInt() else 0

                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Tasks Complete",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$taskPercent%",
                            style = MaterialTheme.typography.headlineLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Text(
                            text = "$taskDoneCount of $taskTotal tasks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                        )
                    }
                }
            }
        }

        // --- Second Row KPIs ---
        item {
            val avgMood = journals.mapNotNull { it.mood }.let { if (it.isNotEmpty()) it.average().roundToInt().toString() else "N/A" }
            val avgEnergy = journals.mapNotNull { it.energy }.let { if (it.isNotEmpty()) it.average().roundToInt().toString() else "N/A" }
            val topStreak = streaks.maxOfOrNull { it.currentStreak } ?: 0

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Reflections Avg Card
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Journal Averages",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Mood $avgMood/10",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Energy $avgEnergy/10",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                // Active Habits / Top Streak
                Card(
                    modifier = Modifier.weight(1f),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Text(
                            text = "Habit Streaks",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "$topStreak Days",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "${habits.size} active habits",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                }
            }
        }

        // --- Overall Journal Reflections Trends Chart ---
        if (recentJournals.isNotEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(modifier = Modifier.padding(20.dp)) {
                        Text(
                            text = "Journal Reflections Trends",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Mood (Purple), Energy (Amber), Productivity (Blue)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(16.dp))

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        ) {
                            val entries = recentJournals.takeLast(7)
                            val purpleColor = Color(0xFF8B5CF6)
                            val amberColor = Color(0xFFF59E0B)
                            val blueColor = MaterialTheme.colorScheme.primary

                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val w = size.width
                                val h = size.height
                                val barWidth = (w / (entries.size * 3.5f)).coerceIn(8f, 24f)
                                val stepX = w / entries.size.toFloat()

                                entries.forEachIndexed { i, j ->
                                    val startX = i * stepX + (stepX - barWidth * 3) / 2f

                                    // Mood Bar
                                    val moodVal = (j.mood ?: 0).toFloat().coerceIn(0f, 10f)
                                    val moodH = (moodVal / 10f) * (h * 0.8f)
                                    drawRect(
                                        color = purpleColor,
                                        topLeft = Offset(startX, h - moodH),
                                        size = Size(barWidth, moodH)
                                    )

                                    // Energy Bar
                                    val energyVal = (j.energy ?: 0).toFloat().coerceIn(0f, 10f)
                                    val energyH = (energyVal / 10f) * (h * 0.8f)
                                    drawRect(
                                        color = amberColor,
                                        topLeft = Offset(startX + barWidth + 2f, h - energyH),
                                        size = Size(barWidth, energyH)
                                    )

                                    // Productivity Bar
                                    val prodVal = (j.productivity ?: 0).toFloat().coerceIn(0f, 10f)
                                    val prodH = (prodVal / 10f) * (h * 0.8f)
                                    drawRect(
                                        color = blueColor,
                                        topLeft = Offset(startX + (barWidth + 2f) * 2, h - prodH),
                                        size = Size(barWidth, prodH)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceAround
                        ) {
                            recentJournals.takeLast(7).forEach { j ->
                                Text(
                                    text = viewModel.formatShortDate(j.date),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontSize = 9.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }

        // --- Weekly Task Completion Chart ---
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text(
                        text = "Weekly Task Completion",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Completed tasks over last 7 days",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    val last7Days = remember {
                        val list = mutableListOf<String>()
                        val c = Calendar.getInstance()
                        val format = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                        for (i in 6 downTo 0) {
                            val calTemp = Calendar.getInstance()
                            calTemp.add(Calendar.DAY_OF_YEAR, -i)
                            list.add(format.format(calTemp.time))
                        }
                        list
                    }

                    val dailyTaskCounts = last7Days.map { d ->
                        tasks.count { it.status == "DONE" && it.completedAt?.startsWith(d) == true }
                    }
                    val maxTasks = maxOf(1, dailyTaskCounts.maxOrNull() ?: 1)

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                    ) {
                        val barColor = MaterialTheme.colorScheme.primary
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val barWidth = w / 12f
                            val stepX = w / last7Days.size.toFloat()

                            dailyTaskCounts.forEachIndexed { i, count ->
                                val barH = (count.toFloat() / maxTasks.toFloat()) * (h * 0.8f)
                                val x = i * stepX + (stepX - barWidth) / 2f
                                drawRect(
                                    color = barColor.copy(alpha = if (count > 0) 1f else 0.2f),
                                    topLeft = Offset(x, h - barH),
                                    size = Size(barWidth, barH.coerceAtLeast(4.dp.toPx()))
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceAround
                    ) {
                        last7Days.forEach { dateStr ->
                            Text(
                                text = viewModel.formatShortDate(dateStr),
                                style = MaterialTheme.typography.labelSmall,
                                fontSize = 9.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // --- 5-Axis Cognitive Balance Radar Chart Card ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("radar_chart_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${radarAxes.size}-Axis Category Balance Radar",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(240.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        val primaryColor = MaterialTheme.colorScheme.primary
                        val gridColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.2f)

                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val centerX = size.width / 2f
                            val centerY = size.height / 2f
                            val radius = minOf(centerX, centerY) * 0.65f
                            val totalAxes = radarAxes.size

                            val gridRings = 4
                            for (ring in 1..gridRings) {
                                val r = radius * (ring / gridRings.toFloat())
                                val gridPath = Path()
                                for (i in 0 until totalAxes) {
                                    val angle = (2 * Math.PI / totalAxes * i - Math.PI / 2)
                                    val x = centerX + (r * cos(angle)).toFloat()
                                    val y = centerY + (r * sin(angle)).toFloat()
                                    if (i == 0) gridPath.moveTo(x, y) else gridPath.lineTo(x, y)
                                }
                                gridPath.close()
                                drawPath(gridPath, color = gridColor, style = Stroke(width = 1.dp.toPx()))
                            }

                            for (i in 0 until totalAxes) {
                                val angle = (2 * Math.PI / totalAxes * i - Math.PI / 2)
                                val endX = centerX + (radius * cos(angle)).toFloat()
                                val endY = centerY + (radius * sin(angle)).toFloat()
                                drawLine(color = gridColor, start = Offset(centerX, centerY), end = Offset(endX, endY), strokeWidth = 1.dp.toPx())
                            }

                            val dataPath = Path()
                            for (i in 0 until totalAxes) {
                                val score = normalizedScores[i]
                                val r = radius * score
                                val angle = (2 * Math.PI / totalAxes * i - Math.PI / 2)
                                val x = centerX + (r * cos(angle)).toFloat()
                                val y = centerY + (r * sin(angle)).toFloat()
                                if (i == 0) dataPath.moveTo(x, y) else dataPath.lineTo(x, y)
                            }
                            dataPath.close()

                            drawPath(dataPath, color = primaryColor.copy(alpha = 0.3f))
                            drawPath(dataPath, color = primaryColor, style = Stroke(width = 2.5.dp.toPx()))

                            for (i in 0 until totalAxes) {
                                val score = normalizedScores[i]
                                val r = radius * score
                                val angle = (2 * Math.PI / totalAxes * i - Math.PI / 2)
                                val x = centerX + (r * cos(angle)).toFloat()
                                val y = centerY + (r * sin(angle)).toFloat()
                                drawCircle(color = primaryColor, radius = 4.dp.toPx(), center = Offset(x, y))
                            }
                        }

                        radarAxes.forEachIndexed { i, label ->
                            val angle = (2 * Math.PI / radarAxes.size * i - Math.PI / 2)
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.offset(
                                        x = (90 * cos(angle)).dp,
                                        y = (90 * sin(angle)).dp
                                    )
                                ) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "${axisValues[i].roundToInt()} pts",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontSize = 10.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Gemini API Key Configuration Section ---
        item {
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    if (geminiApiKey.isNotBlank() && !isApiKeySetupExpanded) {
                        // Collapsed summary view when API key is already configured
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        text = "Gemini API Key: Configured ✓",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Language: $userAiLanguage • Format: $userAiMode",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                            OutlinedButton(
                                onClick = { isApiKeySetupExpanded = true },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                            ) {
                                Text("Edit Config", fontSize = 12.sp)
                            }
                        }
                    } else {
                        // Expanded view when key is blank or when user clicks Edit Config
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Gemini API & AI Language Setup",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (geminiApiKey.isNotBlank()) {
                                TextButton(
                                    onClick = { isApiKeySetupExpanded = false },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text("Collapse", fontSize = 12.sp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Enter your Google Gemini API key, select language, and choose response format (Detailed or Compact).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = apiKeyInput,
                            onValueChange = { apiKeyInput = it },
                            label = { Text("Gemini API Key") },
                            singleLine = true,
                            visualTransformation = if (showApiKeySecret) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showApiKeySecret = !showApiKeySecret }) {
                                    Icon(
                                        imageVector = if (showApiKeySecret) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Toggle key visibility"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        // AI Output Language Selector
                        val languages = listOf(
                            "English",
                            "Persian (فارسی)",
                            "German (Deutsch)",
                            "French (Français)",
                            "Spanish (Español)",
                            "Arabic (العربية)",
                            "Turkish (Türkçe)"
                        )

                        ExposedDropdownMenuBox(
                            expanded = languageDropdownExpanded,
                            onExpandedChange = { languageDropdownExpanded = !languageDropdownExpanded },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = userAiLanguage,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("AI Coaching Output Language") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = languageDropdownExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )

                            ExposedDropdownMenu(
                                expanded = languageDropdownExpanded,
                                onDismissRequest = { languageDropdownExpanded = false }
                            ) {
                                languages.forEach { lang ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = lang,
                                                fontWeight = if (lang == userAiLanguage) FontWeight.Bold else FontWeight.Normal,
                                                color = if (lang == userAiLanguage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                                            )
                                        },
                                        onClick = {
                                            viewModel.saveAiLanguage(lang)
                                            languageDropdownExpanded = false
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // AI Output Format Mode (Detailed vs Compact)
                        Text(
                            text = "AI Response Detail Mode:",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            FilterChip(
                                selected = userAiMode == "Detailed",
                                onClick = { viewModel.saveAiMode("Detailed") },
                                label = { Text("Detailed (Comprehensive)") },
                                modifier = Modifier.testTag("ai_mode_detailed_chip")
                            )
                            FilterChip(
                                selected = userAiMode == "Compact",
                                onClick = { viewModel.saveAiMode("Compact") },
                                label = { Text("Compact (Summarized)") },
                                modifier = Modifier.testTag("ai_mode_compact_chip")
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Open Google AI Studio Link Button
                            OutlinedButton(
                                onClick = {
                                    try {
                                        uriHandler.openUri("https://aistudio.google.com/app/apikey")
                                    } catch (e: Exception) {
                                        viewModel.showToast("Visit https://aistudio.google.com/app/apikey")
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Get API Key", fontSize = 12.sp)
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (geminiApiKey.isNotBlank()) {
                                    OutlinedButton(
                                        onClick = {
                                            apiKeyInput = ""
                                            viewModel.saveGeminiApiKey("")
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Text("Clear", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                                    }
                                }

                                Button(
                                    onClick = { viewModel.saveGeminiApiKey(apiKeyInput) },
                                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp)
                                ) {
                                    Text("Save Key", fontSize = 12.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // --- Gemini AI Insights Card ---
        item {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ai_insights_card"),
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Cognitive AI Insights",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Button(
                            onClick = { viewModel.analyzeDataWithAI() },
                            enabled = aiState !is AiAnalysisState.Loading,
                            modifier = Modifier.testTag("analyze_ai_button")
                        ) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Analyze")
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    when (val state = aiState) {
                        is AiAnalysisState.Idle -> {
                            Text(
                                text = "Tap 'Analyze' to synthesize your 30-day task completion, habit consistency, and energy trends into actionable strategies.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        is AiAnalysisState.Loading -> {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(24.dp)
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp))
                                Spacer(modifier = Modifier.width(12.dp))
                                Text("Synthesizing metrics with Gemini...", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        is AiAnalysisState.Success -> {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surface,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Box(modifier = Modifier.padding(16.dp)) {
                                    MarkdownText(markdown = state.insight)
                                }
                            }
                        }
                        is AiAnalysisState.Error -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // --- Bottom Small Producer Footer ---
        item {
            val uriHandler = LocalUriHandler.current
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        try {
                            uriHandler.openUri("https://github.com/RMNO21")
                        } catch (e: Exception) {
                            // ignore
                        }
                    },
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.testTag("github_profile_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInNew,
                        contentDescription = "GitHub",
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Raman's GitHub",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Text(
                    text = "Created by Raman Tondro (github.com/RMNO21)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    fontSize = 11.sp
                )
            }
        }
    }
}

fun calculateCategoryPoints(
    habits: List<Habit>,
    habitLogs: List<HabitLog>,
    completedTasks: List<Task>
): Map<String, Double> {
    val categoryPoints = mutableMapOf<String, Double>()
    val habitMap = habits.associateBy { it.id }

    val processedHabitIds = mutableSetOf<Int>()

    // 1. Process Completed Tasks
    for (task in completedTasks) {
        val durationMins = task.estimatedMinutes ?: task.actualMinutes ?: 0
        val timePoints = (durationMins / 30.0) * 0.5

        if (task.habitId != null && habitMap.containsKey(task.habitId)) {
            val linkedHabit = habitMap[task.habitId]!!
            val habitDuration = if (durationMins > 0) durationMins else linkedHabit.targetDuration
            val totalPoints = 1.0 + (habitDuration / 30.0) * 0.5
            val category = linkedHabit.category.ifBlank { task.category }
            
            categoryPoints[category] = (categoryPoints[category] ?: 0.0) + totalPoints
            processedHabitIds.add(linkedHabit.id)
        } else {
            val totalPoints = 0.5 + timePoints
            val category = task.category.ifBlank { "Others" }
            categoryPoints[category] = (categoryPoints[category] ?: 0.0) + totalPoints
        }
    }

    // 2. Process Standalone Habit Logs
    for (log in habitLogs) {
        val habit = habitMap[log.habitId] ?: continue
        if (processedHabitIds.contains(habit.id)) {
            continue
        }
        val durationMins = if (log.duration > 0) log.duration else habit.targetDuration
        val timePoints = (durationMins / 30.0) * 0.5
        val totalPoints = 1.0 + timePoints
        val category = habit.category.ifBlank { "Others" }
        categoryPoints[category] = (categoryPoints[category] ?: 0.0) + totalPoints
    }

    return categoryPoints
}
