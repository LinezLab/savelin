package com.pinfold.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.pinfold.app.ui.glass.SavelinGlassDialog
import com.pinfold.app.ui.glass.theme.ClearType
import com.pinfold.app.ui.glass.theme.clear
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

internal const val WHEEL_REPEAT = 1000
internal const val WHEEL_CENTER_CYCLE = WHEEL_REPEAT / 2

internal fun <T> wheelValueAt(base: List<T>, index: Int): T {
    val normalized = ((index % base.size) + base.size) % base.size
    return base[normalized]
}

internal fun <T> wheelStartIndex(base: List<T>, value: T): Int =
    WHEEL_CENTER_CYCLE * base.size + base.indexOf(value)

internal fun wheelNormalizedIndex(index: Int, baseSize: Int): Int =
    WHEEL_CENTER_CYCLE * baseSize + ((index % baseSize) + baseSize) % baseSize

internal fun hourIn24(hour12: Int, pm: Boolean): Int =
    (hour12.coerceIn(1, 12) % 12) + if (pm) 12 else 0

internal fun dateWheelUtcMillis(year: Int, month: Int, day: Int): Long {
    val safeYear = year.coerceIn(1900, 9999)
    val safeMonth = month.coerceIn(1, 12)
    val safeDay = day.coerceIn(1, YearMonth.of(safeYear, safeMonth).lengthOfMonth())
    return LocalDate.of(safeYear, safeMonth, safeDay)
        .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
}

internal fun reminderTriggerAt(
    selectedDateUtcMillis: Long?,
    hour: Int,
    minute: Int,
    now: Long = System.currentTimeMillis(),
): Long? {
    val dateMillis = selectedDateUtcMillis ?: return null
    val date = Instant.ofEpochMilli(dateMillis).atZone(ZoneId.systemDefault()).toLocalDate()
    val trigger = LocalDateTime.of(date, LocalTime.of(hour.coerceIn(0, 23), minute.coerceIn(0, 59)))
        .atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    return if (trigger > now) trigger else null
}

@Composable
internal fun ReminderPickerDialog(
    onDismiss: () -> Unit,
    onPick: (Long) -> Unit,
    ink: Color? = null,
) {
    var step by remember { mutableStateOf(1) }
    val initialDate = remember { LocalDate.now().plusDays(1) }
    var pickedYear by remember { mutableStateOf(initialDate.year) }
    var pickedMonth by remember { mutableStateOf(initialDate.monthValue) }
    var pickedDay by remember { mutableStateOf(initialDate.dayOfMonth) }
    val years = remember(initialDate.year) { ((initialDate.year - 1)..(initialDate.year + 5)).toList() }
    val months = remember { (1..12).toList() }
    val days = remember { (1..31).toList() }
    var hour12 by remember { mutableStateOf(9) }
    var minute by remember { mutableStateOf(0) }
    var pm by remember { mutableStateOf(false) }
    val contentInk = ink ?: clear.onGlassSoft
    val trigger = reminderTriggerAt(
        dateWheelUtcMillis(pickedYear, pickedMonth, pickedDay),
        hourIn24(hour12, pm),
        minute,
    )
    SavelinGlassDialog(
        onDismiss = onDismiss,
        title = if (step == 1) "Reminder date" else "Reminder time",
        confirm = if (step == 1) "Next" else "Set reminder",
        onConfirm = {
            if (step == 1) step = 2
            else if (trigger != null) {
                onPick(trigger)
                onDismiss()
            }
        },
        confirmEnabled = step == 1 || trigger != null,
        dismiss = "Cancel",
        ink = null,
    ) {
        if (step == 1) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Wheel(
                    values = years,
                    selected = pickedYear,
                    label = { it.toString() },
                    onSelect = { pickedYear = it },
                    ink = contentInk,
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = months,
                    selected = pickedMonth,
                    label = { it.toString().padStart(2, '0') },
                    onSelect = { pickedMonth = it },
                    ink = contentInk,
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = days,
                    selected = pickedDay,
                    label = { it.toString().padStart(2, '0') },
                    onSelect = { pickedDay = it },
                    ink = contentInk,
                    modifier = Modifier.weight(1f),
                )
            }
        } else {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Wheel(
                    values = listOf(12, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11),
                    selected = hour12,
                    label = { it.toString() },
                    onSelect = { hour12 = it },
                    ink = contentInk,
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = (0..59).toList(),
                    selected = minute,
                    label = { it.toString().padStart(2, '0') },
                    onSelect = { minute = it },
                    ink = contentInk,
                    modifier = Modifier.weight(1f),
                )
                Wheel(
                    values = listOf(false, true),
                    selected = pm,
                    label = { if (it) "PM" else "AM" },
                    onSelect = { pm = it },
                    ink = contentInk,
                    modifier = Modifier.weight(1f),
                )
            }
            if (trigger == null) Text("Choose a future time", color = contentInk)
        }
    }
}

@Composable
private fun <T> Wheel(
    values: List<T>,
    selected: T,
    label: (T) -> String,
    onSelect: (T) -> Unit,
    ink: Color,
    modifier: Modifier = Modifier,
    rowHeight: Dp = 44.dp,
) {
    val state = rememberLazyListState()
    val flingBehavior = rememberSnapFlingBehavior(state)
    val scope = rememberCoroutineScope()
    val count = values.size * WHEEL_REPEAT
    val startIndex = wheelStartIndex(values, selected)
    val centeredIndex by remember(values, startIndex) {
        derivedStateOf {
            val layoutInfo = state.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
            layoutInfo.visibleItemsInfo
                .minByOrNull { abs(it.offset + it.size / 2f - viewportCenter) }
                ?.index ?: startIndex
        }
    }
    val centeredValue = wheelValueAt(values, centeredIndex)
    LaunchedEffect(startIndex) {
        state.scrollToItem(startIndex)
    }
    LaunchedEffect(centeredValue) {
        if (centeredValue != selected) onSelect(centeredValue)
    }
    LaunchedEffect(Unit) {
        var wasScrolling = false
        snapshotFlow { state.isScrollInProgress }
            .distinctUntilChanged()
            .collect { scrolling ->
                if (wasScrolling && !scrolling) {
                    val want = wheelNormalizedIndex(centeredIndex, values.size)
                    if (centeredIndex != want) state.scrollToItem(want)
                }
                wasScrolling = scrolling
            }
    }
    Box(modifier.height(rowHeight * 5)) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Box(
                Modifier.fillMaxWidth().height(rowHeight)
                    .background(ink.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
            )
        }
        LazyColumn(
            state = state,
            modifier = Modifier.fillMaxSize(),
            flingBehavior = flingBehavior,
            overscrollEffect = null,
            contentPadding = PaddingValues(vertical = rowHeight * 2),
        ) {
            items(count) { index ->
                val value = wheelValueAt(values, index)
                val isSelected = index == centeredIndex
                Box(
                    Modifier.fillMaxWidth().height(rowHeight).clickable {
                        onSelect(value)
                        scope.launch { state.animateScrollToItem(index) }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(value),
                        color = if (isSelected) ink else ink.copy(alpha = 0.55f),
                        style = if (isSelected) ClearType.BodyStrong else ClearType.Body,
                    )
                }
            }
        }
    }
}
