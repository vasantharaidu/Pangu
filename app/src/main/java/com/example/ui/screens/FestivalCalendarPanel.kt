package com.example.ui.screens

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.CustomFestivalEntry
import com.example.ui.theme.GlobalFestivalEngine
import com.example.ui.theme.SeasonalAdminConfig
import com.example.ui.theme.SeasonalDateWindow
import com.example.ui.theme.SeasonalThemeSpec
import java.util.Calendar

private val MONTH_LABELS = arrayOf("", "Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")

private fun formatYmd(year: Int, month: Int, day: Int): String =
    "${MONTH_LABELS.getOrElse(month.coerceIn(1, 12)) { "Jan" }} $day, $year"

private fun formatMd(month: Int, day: Int): String =
    "${MONTH_LABELS.getOrElse(month.coerceIn(1, 12)) { "Jan" }} $day"

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PerpetualFestivalCalendarCard(
    seasonalConfig: SeasonalAdminConfig,
    onUpdateConfig: (SeasonalAdminConfig) -> Unit
) {
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var selectedYear by remember { mutableIntStateOf(currentYear) }
    var selectedScope by remember { mutableStateOf("ALL") }
    var expanded by remember { mutableStateOf(false) }
    var showAddDialog by remember { mutableStateOf(false) }

    val scheduled = remember(selectedYear, selectedScope, seasonalConfig.customFestivals) {
        GlobalFestivalEngine.festivalsForYear(
            year = selectedYear,
            scope = selectedScope,
            customFestivals = seasonalConfig.customFestivals
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Perpetual Festival Calendar",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${scheduled.size} festivals auto-computed for $selectedYear (every year forever)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("owner_festival_calendar_toggle")
                ) {
                    Icon(
                        imageVector = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                        contentDescription = if (expanded) "Collapse festival calendar" else "Expand festival calendar"
                    )
                }
            }

            // Always show quick Add Manual Festival button using Calendar Date Picker
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { showAddDialog = true },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("owner_add_manual_festival_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Manual Festival")
                }
                OutlinedButton(
                    onClick = { expanded = !expanded },
                    modifier = Modifier.testTag("owner_browse_calendar_button")
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (expanded) "Hide" else "Browse")
                }
            }

            // Show user-added manual festivals right away so they're easy to manage/remove
            if (seasonalConfig.customFestivals.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Custom Manual Dates (${seasonalConfig.customFestivals.size})",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    seasonalConfig.customFestivals.forEach { entry ->
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                                    Text(
                                        text = entry.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.formatDateLabel()} • ${entry.currencyScope}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        onUpdateConfig(
                                            seasonalConfig.copy(
                                                customFestivals = seasonalConfig.customFestivals.filterNot { it.id == entry.id }
                                            )
                                        )
                                    },
                                    modifier = Modifier.testTag("owner_delete_custom_festival_${entry.id}")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DeleteOutline,
                                        contentDescription = "Delete ${entry.name}",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = expanded) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.18f))

                    // Year stepper for browsing ANY year
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = { selectedYear = (selectedYear - 1).coerceAtLeast(1900) },
                            modifier = Modifier.testTag("owner_calendar_prev_year")
                        ) {
                            Icon(Icons.Rounded.ChevronLeft, contentDescription = "Previous year")
                        }
                        Text(
                            text = "Year $selectedYear",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold
                        )
                        IconButton(
                            onClick = { selectedYear = (selectedYear + 1).coerceAtMost(2200) },
                            modifier = Modifier.testTag("owner_calendar_next_year")
                        ) {
                            Icon(Icons.Rounded.ChevronRight, contentDescription = "Next year")
                        }
                    }

                    // Quick year + category filter chips
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(currentYear, currentYear + 1, currentYear + 2).forEach { yr ->
                            FilterChip(
                                selected = selectedYear == yr,
                                onClick = { selectedYear = yr },
                                label = { Text("$yr") },
                                modifier = Modifier.testTag("owner_calendar_year_$yr")
                            )
                        }
                    }

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        listOf(
                            "ALL" to "All",
                            "INDIAN" to "Indian",
                            "INTERNATIONAL" to "International",
                            "INR" to "INR",
                            "USD" to "USD"
                        ).forEach { (key, label) ->
                            FilterChip(
                                selected = selectedScope == key,
                                onClick = { selectedScope = key },
                                label = { Text(label) },
                                modifier = Modifier.testTag("owner_calendar_scope_$key")
                            )
                        }
                    }

                    // Scrollable festival list for the selected year
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 300.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        scheduled.forEach { item ->
                            val dotColor = when (item.category) {
                                GlobalFestivalEngine.FestivalCategory.INDIAN -> Color(0xFFF97316)
                                GlobalFestivalEngine.FestivalCategory.INTERNATIONAL -> Color(0xFF38BDF8)
                                GlobalFestivalEngine.FestivalCategory.CUSTOM -> Color(0xFFFBBF24)
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.7f),
                                        RoundedCornerShape(10.dp)
                                    )
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .background(dotColor, CircleShape)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = item.name,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = item.category.label,
                                        fontSize = 10.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (item.startDate == item.endDate) item.startDate else "${item.startDate} – ${item.endDate}",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        AddCustomFestivalDialog(
            defaultYear = selectedYear,
            onDismiss = { showAddDialog = false },
            onSave = { entry ->
                onUpdateConfig(
                    seasonalConfig.copy(
                        customFestivals = seasonalConfig.customFestivals + entry
                    )
                )
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddCustomFestivalDialog(
    defaultYear: Int,
    onDismiss: () -> Unit,
    onSave: (CustomFestivalEntry) -> Unit
) {
    val context = LocalContext.current
    val today = remember { Calendar.getInstance() }
    var name by remember { mutableStateOf("") }
    var greeting by remember { mutableStateOf("") }
    var startYear by remember { mutableIntStateOf(defaultYear) }
    var startMonth by remember { mutableIntStateOf(today.get(Calendar.MONTH) + 1) }
    var startDay by remember { mutableIntStateOf(today.get(Calendar.DAY_OF_MONTH)) }
    var endYear by remember { mutableIntStateOf(defaultYear) }
    var endMonth by remember { mutableIntStateOf(today.get(Calendar.MONTH) + 1) }
    var endDay by remember { mutableIntStateOf(today.get(Calendar.DAY_OF_MONTH)) }
    var repeatYearly by remember { mutableStateOf(true) }
    var currencyScope by remember { mutableStateOf("ALL") }

    fun openCalendar(year: Int, month: Int, day: Int, onPicked: (Int, Int, Int) -> Unit) {
        DatePickerDialog(
            context,
            { _, y, mZero, d -> onPicked(y, mZero + 1, d) },
            year,
            (month - 1).coerceIn(0, 11),
            day.coerceIn(1, 31)
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Manual Festival") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Festival Name") },
                    placeholder = { Text("e.g., Thai Pongal, Local Fair") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_festival_name_input")
                )
                OutlinedTextField(
                    value = greeting,
                    onValueChange = { greeting = it },
                    label = { Text("Greeting Message (optional)") },
                    placeholder = { Text("Happy celebrations!") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_festival_greeting_input")
                )

                Text(
                    text = "Select Dates from Calendar",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(
                    onClick = {
                        openCalendar(startYear, startMonth, startDay) { y, m, d ->
                            startYear = y
                            startMonth = m
                            startDay = d
                            if (!repeatYearly && (endYear < y || (endYear == y && (endMonth < m || (endMonth == m && endDay < d))))) {
                                endYear = y
                                endMonth = m
                                endDay = d
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_festival_start_date_button")
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (repeatYearly) "Start: ${formatMd(startMonth, startDay)}"
                        else "Start: ${formatYmd(startYear, startMonth, startDay)}"
                    )
                }
                OutlinedButton(
                    onClick = {
                        openCalendar(endYear, endMonth, endDay) { y, m, d ->
                            endYear = y
                            endMonth = m
                            endDay = d
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_festival_end_date_button")
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (repeatYearly) "End: ${formatMd(endMonth, endDay)}"
                        else "End: ${formatYmd(endYear, endMonth, endDay)}"
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = repeatYearly,
                        onCheckedChange = { repeatYearly = it },
                        modifier = Modifier.testTag("custom_festival_repeat_checkbox")
                    )
                    Text(
                        text = "Repeat automatically every year",
                        style = MaterialTheme.typography.bodySmall
                    )
                }

                Text(
                    text = "Region / Currency",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    listOf("ALL", "INR", "USD", "EUR", "GBP", "AED", "SGD", "MYR", "JPY", "AUD", "CAD").forEach { code ->
                        FilterChip(
                            selected = currencyScope == code,
                            onClick = { currencyScope = code },
                            label = { Text(code) },
                            modifier = Modifier.testTag("custom_festival_scope_$code")
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = {
                    val trimmed = name.trim()
                    onSave(
                        CustomFestivalEntry(
                            id = "custom_${System.currentTimeMillis()}",
                            name = trimmed,
                            badgeLabel = trimmed,
                            greetingText = greeting.trim().ifBlank { "Happy $trimmed!" },
                            startYear = startYear,
                            startMonth = startMonth,
                            startDay = startDay,
                            endYear = endYear,
                            endMonth = endMonth,
                            endDay = endDay,
                            repeatYearly = repeatYearly,
                            currencyScope = currencyScope,
                            overlayKey = "SPARKS"
                        )
                    )
                },
                modifier = Modifier.testTag("custom_festival_save_button")
            ) {
                Text("Save Festival")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
internal fun CalendarDateWindowEditorDialog(
    theme: SeasonalThemeSpec,
    initialWindow: SeasonalDateWindow,
    onDismiss: () -> Unit,
    onSave: (SeasonalDateWindow) -> Unit
) {
    val context = LocalContext.current
    val curYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
    var sm by remember { mutableIntStateOf(initialWindow.startMonth) }
    var sd by remember { mutableIntStateOf(initialWindow.startDay) }
    var em by remember { mutableIntStateOf(initialWindow.endMonth) }
    var ed by remember { mutableIntStateOf(initialWindow.endDay) }

    fun pick(month: Int, day: Int, onPicked: (Int, Int) -> Unit) {
        DatePickerDialog(
            context,
            { _, _, mZero, d -> onPicked(mZero + 1, d) },
            curYear,
            (month - 1).coerceIn(0, 11),
            day.coerceIn(1, 31)
        ).show()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Date Window: ${theme.badgeLabel}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Pick start and end dates from the calendar:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedButton(
                    onClick = { pick(sm, sd) { m, d -> sm = m; sd = d } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_window_start_picker")
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Start: ${formatMd(sm, sd)}")
                }
                OutlinedButton(
                    onClick = { pick(em, ed) { m, d -> em = m; ed = d } },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("theme_window_end_picker")
                ) {
                    Icon(Icons.Rounded.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("End: ${formatMd(em, ed)}")
                }
                Text(
                    text = "Repeats yearly: ${SeasonalDateWindow(sm, sd, em, ed).formatLabel()}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(SeasonalDateWindow(sm, sd, em, ed)) },
                modifier = Modifier.testTag("theme_window_save_button")
            ) {
                Text("Save Window")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
