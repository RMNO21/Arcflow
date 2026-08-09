package com.example.ui

import androidx.compose.ui.graphics.Color
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class RelativeDeadlineInfo(
    val displayText: String,
    val textColor: Color,
    val isOverdue: Boolean,
    val urgencyLevel: UrgencyLevel
)

enum class UrgencyLevel {
    NORMAL,  // > 24 Hours
    YELLOW,  // < 24 Hours
    RED      // < 1 Hour or Overdue
}

object DeadlineUtils {
    /**
     * Requirement 3: Dynamic Relative Deadline Formatting
     * Days Remaining (> 24 Hours): Display days remaining (e.g., 3 days left). Text color: Normal / Default.
     * Hours Remaining (< 24 Hours): Display hours remaining without minutes (e.g., 5 hours left). Text color: Yellow.
     * Minutes Remaining (< 1 Hour): Display minutes remaining (e.g., 25 minutes left). Text color: Red.
     */
    fun formatRelativeDeadline(
        dueDateStr: String?,
        dueTimeStr: String?,
        normalColor: Color = Color.Unspecified
    ): RelativeDeadlineInfo? {
        if (dueDateStr.isNullOrBlank()) return null

        val timeStr = if (!dueTimeStr.isNullOrBlank()) dueTimeStr else "23:59"
        val fullDateTimeStr = "$dueDateStr $timeStr"

        val sdf = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault())
        val deadlineDate: Date = try {
            sdf.parse(fullDateTimeStr) ?: return null
        } catch (e: Exception) {
            return null
        }

        val nowMs = System.currentTimeMillis()
        val deadlineMs = deadlineDate.time
        val diffMs = deadlineMs - nowMs

        val redColor = Color(0xFFEF5350)
        val yellowColor = Color(0xFFFFB300)

        if (diffMs < 0) {
            // Overdue
            val overdueMs = -diffMs
            val overdueMins = (overdueMs / (1000 * 60)).toInt()
            val overdueHours = (overdueMs / (1000 * 60 * 60)).toInt()
            val overdueDays = (overdueMs / (1000 * 60 * 60 * 24)).toInt()

            val text = when {
                overdueMins < 60 -> "Overdue by ${maxOf(1, overdueMins)}m"
                overdueHours < 24 -> "Overdue by ${overdueHours}h"
                else -> "Overdue by ${overdueDays}d"
            }
            return RelativeDeadlineInfo(
                displayText = text,
                textColor = redColor,
                isOverdue = true,
                urgencyLevel = UrgencyLevel.RED
            )
        }

        val diffMins = (diffMs / (1000 * 60)).toInt()
        val diffHours = (diffMs / (1000 * 60 * 60)).toInt()
        val diffDays = (diffMs / (1000 * 60 * 60 * 24)).toInt()

        return when {
            diffMins < 60 -> {
                RelativeDeadlineInfo(
                    displayText = "${maxOf(1, diffMins)} mins left",
                    textColor = redColor,
                    isOverdue = false,
                    urgencyLevel = UrgencyLevel.RED
                )
            }
            diffHours < 24 -> {
                RelativeDeadlineInfo(
                    displayText = "${diffHours} hours left",
                    textColor = yellowColor,
                    isOverdue = false,
                    urgencyLevel = UrgencyLevel.YELLOW
                )
            }
            else -> {
                val displayDays = if (diffDays == 0) 1 else diffDays
                RelativeDeadlineInfo(
                    displayText = "${displayDays} days left",
                    textColor = normalColor,
                    isOverdue = false,
                    urgencyLevel = UrgencyLevel.NORMAL
                )
            }
        }
    }

    fun getTodayISO(): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    }

    /**
     * Requirement 5: Calculate next date for Daily and Flexible Weekly recurring tasks
     */
    fun computeNextRecurringDate(
        currentDueDate: String?,
        repeatType: String?,
        repeatDayOfWeek: String?
    ): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
        val baseDate = if (!currentDueDate.isNullOrBlank()) {
            try { sdf.parse(currentDueDate) ?: Date() } catch (e: Exception) { Date() }
        } else {
            Date()
        }

        val cal = Calendar.getInstance()
        cal.time = baseDate

        // If base date is in the past, anchor from today instead
        if (cal.timeInMillis < System.currentTimeMillis() - (24 * 60 * 60 * 1000)) {
            cal.time = Date()
        }

        val typeLower = repeatType?.lowercase(Locale.getDefault()) ?: ""
        if (typeLower.contains("daily")) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            return sdf.format(cal.time)
        }

        if (typeLower.contains("weekly")) {
            val selectedDaysList = repeatDayOfWeek?.split(",")?.map { it.trim().lowercase(Locale.getDefault()) } ?: emptyList()
            val targetCalendarDays = mutableSetOf<Int>()

            selectedDaysList.forEach { dayStr ->
                when {
                    dayStr.startsWith("mon") -> targetCalendarDays.add(Calendar.MONDAY)
                    dayStr.startsWith("tue") -> targetCalendarDays.add(Calendar.TUESDAY)
                    dayStr.startsWith("wed") -> targetCalendarDays.add(Calendar.WEDNESDAY)
                    dayStr.startsWith("thu") -> targetCalendarDays.add(Calendar.THURSDAY)
                    dayStr.startsWith("fri") -> targetCalendarDays.add(Calendar.FRIDAY)
                    dayStr.startsWith("sat") -> targetCalendarDays.add(Calendar.SATURDAY)
                    dayStr.startsWith("sun") -> targetCalendarDays.add(Calendar.SUNDAY)
                }
            }

            if (targetCalendarDays.isEmpty()) {
                // Default to +7 days if no specific day parsed
                cal.add(Calendar.DAY_OF_YEAR, 7)
                return sdf.format(cal.time)
            }

            // Move forward day by day until hitting one of the selected target days
            for (i in 1..7) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
                if (targetCalendarDays.contains(cal.get(Calendar.DAY_OF_WEEK))) {
                    return sdf.format(cal.time)
                }
            }
        }

        // Default fallback +1 day
        cal.add(Calendar.DAY_OF_YEAR, 1)
        return sdf.format(cal.time)
    }
}
