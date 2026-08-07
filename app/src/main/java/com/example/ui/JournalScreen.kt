package com.example.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.JournalEntry
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JournalScreen(viewModel: MainViewModel) {
    val journals by viewModel.journals.collectAsState(initial = emptyList())

    // Selected Date State
    val calendar = remember { Calendar.getInstance() }
    var selectedDateStr by remember { mutableStateOf(viewModel.getTodayISO()) }
    var showCalendarModal by remember { mutableStateOf(false) }

    // Find entry for selected date
    val existingEntry = journals.find { it.date == selectedDateStr }

    // Slider & conditional inputs state
    var energySlider by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.energy?.toFloat()) }
    var energyNote by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.energyNote ?: "") }

    var moodSlider by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.mood?.toFloat()) }
    var moodNote by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.moodNote ?: "") }

    var productivitySlider by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.productivity?.toFloat()) }
    var productivityNote by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.productivityNote ?: "") }

    var sleepQualitySlider by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.sleepQuality?.toFloat()) }
    var sleepStartTime by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.sleepStartTime ?: "23:00") }
    var sleepEndTime by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.sleepEndTime ?: "07:00") }

    var reflections by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.reflections ?: "") }
    var gratitude by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.gratitude ?: "") }
    var worries by remember(selectedDateStr, existingEntry) { mutableStateOf(existingEntry?.worries ?: "") }

    Scaffold { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
        ) {
            Text(
                text = "Journal & Reflections",
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Calendar Navigation Control Bar
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            selectedDateStr = offsetDate(selectedDateStr, -1)
                        },
                        modifier = Modifier.testTag("journal_prev_date_button")
                    ) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous Day")
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clickable { showCalendarModal = true }
                            .padding(horizontal = 12.dp, vertical = 6.dp)
                            .testTag("journal_calendar_modal_button")
                    ) {
                        Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = viewModel.formatDate(selectedDateStr),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = {
                            selectedDateStr = offsetDate(selectedDateStr, 1)
                        },
                        modifier = Modifier.testTag("journal_next_date_button")
                    ) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next Day")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Metric 1: ENERGY
                item {
                    MetricCard(
                        title = "1. Energy Level",
                        value = energySlider,
                        onValueChange = { energySlider = it },
                        noteText = energyNote,
                        onNoteChange = { energyNote = it },
                        noteLabel = "Energy Note (optional context)"
                    )
                }

                // Metric 2: MOOD
                item {
                    MetricCard(
                        title = "2. Mood Rating",
                        value = moodSlider,
                        onValueChange = { moodSlider = it },
                        noteText = moodNote,
                        onNoteChange = { moodNote = it },
                        noteLabel = "Mood Note (optional context)"
                    )
                }

                // Metric 3: PRODUCTIVITY
                item {
                    MetricCard(
                        title = "3. Productivity Rating",
                        value = productivitySlider,
                        onValueChange = { productivitySlider = it },
                        noteText = productivityNote,
                        onNoteChange = { productivityNote = it },
                        noteLabel = "Productivity Note (optional context)"
                    )
                }

                // Metric 4: SLEEP QUALITY
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "4. Sleep Quality",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = sleepQualitySlider?.let { "${it.toInt()}/10" } ?: "No Log",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (sleepQualitySlider != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Slider(
                                value = sleepQualitySlider ?: 5f,
                                onValueChange = { sleepQualitySlider = it },
                                valueRange = 1f..10f,
                                steps = 8,
                                modifier = Modifier.fillMaxWidth()
                            )

                            if (sleepQualitySlider != null) {
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = sleepStartTime,
                                        onValueChange = { sleepStartTime = it },
                                        label = { Text("Bedtime (Start)") },
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = sleepEndTime,
                                        onValueChange = { sleepEndTime = it },
                                        label = { Text("Wake Time (End)") },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Quick Journal Prompts: Gratitude & Future Worries
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = "Quick Mindset Prompts (Optional)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )

                            OutlinedTextField(
                                value = gratitude,
                                onValueChange = { gratitude = it },
                                label = { Text("What am I happy, glad, or grateful for today...") },
                                placeholder = { Text("e.g. Good coffee, smooth meeting, supportive friend") },
                                maxLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("journal_gratitude_input")
                            )

                            OutlinedTextField(
                                value = worries,
                                onValueChange = { worries = it },
                                label = { Text("What am I worried about regarding tomorrow/future...") },
                                placeholder = { Text("e.g. Upcoming deadline, presentation, tight schedule") },
                                maxLines = 2,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("journal_worries_input")
                            )
                        }
                    }
                }

                // General Reflections / Notes
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = "General Reflections & Intentions",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedTextField(
                                value = reflections,
                                onValueChange = { reflections = it },
                                placeholder = { Text("Log thoughts, wins, or takeaways for this day...") },
                                minLines = 3,
                                maxLines = 6,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("journal_reflections_input")
                            )
                        }
                    }
                }

                // Save Action Button
                item {
                    Button(
                        onClick = {
                            viewModel.saveJournalEntry(
                                date = selectedDateStr,
                                energy = energySlider?.toInt(),
                                energyNote = energyNote.ifBlank { null },
                                mood = moodSlider?.toInt(),
                                moodNote = moodNote.ifBlank { null },
                                productivity = productivitySlider?.toInt(),
                                productivityNote = productivityNote.ifBlank { null },
                                sleepQuality = sleepQualitySlider?.toInt(),
                                sleepStartTime = if (sleepQualitySlider != null) sleepStartTime else null,
                                sleepEndTime = if (sleepQualitySlider != null) sleepEndTime else null,
                                reflections = reflections.ifBlank { null },
                                gratitude = gratitude.ifBlank { null },
                                worries = worries.ifBlank { null }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("save_journal_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Save Reflection for $selectedDateStr", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showCalendarModal) {
        JournalCalendarModal(
            journals = journals,
            selectedDate = selectedDateStr,
            onDateSelected = { date ->
                selectedDateStr = date
                showCalendarModal = false
            },
            onDismiss = { showCalendarModal = false }
        )
    }
}

@Composable
private fun MetricCard(
    title: String,
    value: Float?,
    onValueChange: (Float) -> Unit,
    noteText: String,
    onNoteChange: (String) -> Unit,
    noteLabel: String
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = value?.let { "${it.toInt()}/10" } ?: "No Log",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (value != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Slider(
                value = value ?: 5f,
                onValueChange = onValueChange,
                valueRange = 1f..10f,
                steps = 8,
                modifier = Modifier.fillMaxWidth()
            )

            if (value != null) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = noteText,
                    onValueChange = onNoteChange,
                    label = { Text(noteLabel) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@Composable
fun JournalCalendarModal(
    journals: List<JournalEntry>,
    selectedDate: String,
    onDateSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val loggedDates = remember(journals) { journals.map { it.date }.toSet() }

    // Generate 30 days around selected date for grid picker
    val days = remember(selectedDate) {
        val list = mutableListOf<String>()
        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        try {
            cal.time = sdf.parse(selectedDate) ?: Date()
        } catch (e: Exception) {}
        
        cal.add(Calendar.DAY_OF_YEAR, -15)
        for (i in 0 until 30) {
            list.add(sdf.format(cal.time))
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        list
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Select Date") },
        text = {
            Column {
                Text(
                    text = "Dates with existing entries are highlighted",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(12.dp))
                LazyVerticalGrid(
                    columns = GridCells.Fixed(5),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.height(260.dp)
                ) {
                    items(days) { dateStr ->
                        val isSelected = dateStr == selectedDate
                        val hasEntry = loggedDates.contains(dateStr)

                        Surface(
                            shape = CircleShape,
                            color = when {
                                isSelected -> MaterialTheme.colorScheme.primary
                                hasEntry -> MaterialTheme.colorScheme.primaryContainer
                                else -> MaterialTheme.colorScheme.surfaceVariant
                            },
                            modifier = Modifier
                                .size(44.dp)
                                .clickable { onDateSelected(dateStr) }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                val shortLabel = try {
                                    val sdfIn = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                                    val sdfOut = SimpleDateFormat("d", Locale.getDefault())
                                    sdfOut.format(sdfIn.parse(dateStr)!!)
                                } catch (e: Exception) {
                                    dateStr.takeLast(2)
                                }

                                Text(
                                    text = shortLabel,
                                    fontSize = 12.sp,
                                    fontWeight = if (hasEntry || isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        isSelected -> MaterialTheme.colorScheme.onPrimary
                                        hasEntry -> MaterialTheme.colorScheme.onPrimaryContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

private fun offsetDate(dateStr: String, daysOffset: Int): String {
    return try {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val date = sdf.parse(dateStr) ?: Date()
        val cal = Calendar.getInstance()
        cal.time = date
        cal.add(Calendar.DAY_OF_YEAR, daysOffset)
        sdf.format(cal.time)
    } catch (e: Exception) {
        dateStr
    }
}
