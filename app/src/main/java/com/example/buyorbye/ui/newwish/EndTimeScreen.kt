package com.example.buyorbye.ui.newwish

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.buyorbye.R
import com.example.buyorbye.ui.theme.Inter
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope

private val EndText = Color(0xFF111827)
private val EndSecondary = Color(0xFF6B7280)
private val EndBorder = Color(0xFFD1D5DB)
private val EndDisabled = Color(0xFFD1D5DB)
private val EndPink = Color(0xFFFFE5F3)
private val EndUnselected = Color(0xFFF3F4F6)

@Composable
fun EndTimeRoute(
    confirmedEndTime: Instant?,
    onBack: () -> Unit,
    onDone: (Instant?) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.systemDefaultZone(),
    zoneId: ZoneId = ZoneId.systemDefault(),
    snackbarHostState: SnackbarHostState = remember { SnackbarHostState() },
) {
    val today = remember(clock, zoneId) { LocalDate.now(clock.withZone(zoneId)) }
    val confirmed = remember(confirmedEndTime, zoneId) {
        confirmedEndTime?.let { ZonedDateTime.ofInstant(it, zoneId) }
    }
    val initialDate = confirmed?.toLocalDate() ?: today.plusDays(7)
    val initialTime = confirmed?.toLocalTime() ?: java.time.LocalTime.of(21, 30)
    val initialHour12 = ((initialTime.hour + 11) % 12) + 1
    val initialMeridiem = if (initialTime.hour < 12) Meridiem.AM else Meridiem.PM

    var modeName by rememberSaveable(confirmedEndTime) { mutableStateOf(EndTimeMode.SetEndTime.name) }
    var selectedEpochDay by rememberSaveable(confirmedEndTime) { mutableStateOf(initialDate.toEpochDay()) }
    var displayedMonthText by rememberSaveable(confirmedEndTime) {
        mutableStateOf(YearMonth.from(initialDate).toString())
    }
    var quickPickName by rememberSaveable(confirmedEndTime) {
        mutableStateOf(EndTimeCalculator.matchingQuickPick(today, initialDate)?.name)
    }
    var hourInput by rememberSaveable(confirmedEndTime) { mutableStateOf(initialHour12.toString()) }
    var minuteInput by rememberSaveable(confirmedEndTime) {
        mutableStateOf(initialTime.minute.toString().padStart(2, '0'))
    }
    var meridiemName by rememberSaveable(confirmedEndTime) { mutableStateOf(initialMeridiem.name) }

    val mode = EndTimeMode.valueOf(modeName)
    val selectedDate = LocalDate.ofEpochDay(selectedEpochDay)
    val displayedMonth = YearMonth.parse(displayedMonthText)
    val quickPick = quickPickName?.let(EndTimeQuickPick::valueOf)
    val meridiem = Meridiem.valueOf(meridiemName)
    val conversion = remember(selectedDate, hourInput, minuteInput, meridiem, zoneId) {
        EndTimeCalculator.toInstant(selectedDate, hourInput, minuteInput, meridiem, zoneId)
    }
    val selectedInstant = (conversion as? EndTimeConversionResult.Valid)?.instant
    val coroutineScope = rememberCoroutineScope()
    val invalidTimeMessage = stringResource(R.string.end_time_invalid)
    val nonexistentTimeMessage = stringResource(R.string.end_time_dst_gap)
    val pastTimeMessage = stringResource(R.string.end_time_past)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.White,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
    ) { innerPadding ->
        EndTimeScreen(
            mode = mode,
            today = today,
            selectedDate = selectedDate,
            displayedMonth = displayedMonth,
            selectedQuickPick = quickPick,
            hourInput = hourInput,
            minuteInput = minuteInput,
            meridiem = meridiem,
            selectedInstant = selectedInstant,
            zoneId = zoneId,
            onBack = onBack,
            onModeSelected = { modeName = it.name },
            onQuickPickSelected = { selected ->
                val date = EndTimeCalculator.dateForQuickPick(today, selected)
                selectedEpochDay = date.toEpochDay()
                displayedMonthText = YearMonth.from(date).toString()
                quickPickName = selected.name
            },
            onPreviousMonth = { displayedMonthText = displayedMonth.minusMonths(1).toString() },
            onNextMonth = { displayedMonthText = displayedMonth.plusMonths(1).toString() },
            onDateSelected = { date ->
                selectedEpochDay = date.toEpochDay()
                quickPickName = EndTimeCalculator.matchingQuickPick(today, date)?.name
            },
            onHourChange = { value -> hourInput = value.filter(Char::isDigit).take(2) },
            onMinuteChange = { value -> minuteInput = value.filter(Char::isDigit).take(2) },
            onMeridiemSelected = { meridiemName = it.name },
            onDone = {
                if (mode == EndTimeMode.NoEndTime) {
                    onDone(null)
                } else {
                    when (conversion) {
                        EndTimeConversionResult.InvalidTime -> coroutineScope.showMessage(
                            snackbarHostState,
                            invalidTimeMessage,
                        )
                        EndTimeConversionResult.NonexistentLocalTime -> coroutineScope.showMessage(
                            snackbarHostState,
                            nonexistentTimeMessage,
                        )
                        is EndTimeConversionResult.Valid -> {
                            if (conversion.instant.isAfter(clock.instant())) {
                                onDone(conversion.instant)
                            } else {
                                coroutineScope.showMessage(
                                    snackbarHostState,
                                    pastTimeMessage,
                                )
                            }
                        }
                    }
                }
            },
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        )
    }
}

private fun CoroutineScope.showMessage(host: SnackbarHostState, message: String) {
    launch { host.showSnackbar(message) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EndTimeScreen(
    mode: EndTimeMode,
    today: LocalDate,
    selectedDate: LocalDate,
    displayedMonth: YearMonth,
    selectedQuickPick: EndTimeQuickPick?,
    hourInput: String,
    minuteInput: String,
    meridiem: Meridiem,
    selectedInstant: Instant?,
    zoneId: ZoneId,
    onBack: () -> Unit,
    onModeSelected: (EndTimeMode) -> Unit,
    onQuickPickSelected: (EndTimeQuickPick) -> Unit,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
    onHourChange: (String) -> Unit,
    onMinuteChange: (String) -> Unit,
    onMeridiemSelected: (Meridiem) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxSize().background(Color.White).testTag("end_time_screen")) {
        NewWishAppBar(title = stringResource(R.string.end_time_title), onBack = onBack)
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 10.dp)
                .padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EndModeSelector(mode, onModeSelected)

            if (mode == EndTimeMode.SetEndTime) {
                EndSectionLabel(stringResource(R.string.end_time_quick_pick))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EndTimeQuickPick.entries.forEach { quickPick ->
                        EndChip(
                            text = quickPick.label(),
                            selected = quickPick == selectedQuickPick,
                            onClick = { onQuickPickSelected(quickPick) },
                        )
                    }
                }

                CalendarCard(
                    month = displayedMonth,
                    today = today,
                    selectedDate = selectedDate,
                    onPreviousMonth = onPreviousMonth,
                    onNextMonth = onNextMonth,
                    onDateSelected = onDateSelected,
                )

                EndSectionLabel(stringResource(R.string.end_time_time_label))
                TimeInputRow(
                    hourInput = hourInput,
                    minuteInput = minuteInput,
                    meridiem = meridiem,
                    onHourChange = onHourChange,
                    onMinuteChange = onMinuteChange,
                    onMeridiemSelected = onMeridiemSelected,
                )

                SummaryCard(selectedInstant = selectedInstant, zoneId = zoneId)
            } else {
                Text(
                    stringResource(R.string.new_wish_no_end_explanation),
                    color = EndSecondary,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(EndUnselected, RoundedCornerShape(12.dp))
                        .padding(14.dp),
                )
            }

            Button(
                onClick = onDone,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = EndText,
                    contentColor = Color.White,
                ),
                modifier = Modifier.fillMaxWidth().height(46.dp).testTag("end_time_done"),
            ) {
                Text(
                    stringResource(R.string.end_time_done),
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 15.sp, lineHeight = 19.sp),
                )
            }
        }
    }
}

@Composable
private fun EndModeSelector(mode: EndTimeMode, onSelected: (EndTimeMode) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        EndModeButton(
            stringResource(R.string.new_wish_no_end_time),
            mode == EndTimeMode.NoEndTime,
            { onSelected(EndTimeMode.NoEndTime) },
            Modifier.weight(1f),
        )
        EndModeButton(
            stringResource(R.string.new_wish_set_end_time),
            mode == EndTimeMode.SetEndTime,
            { onSelected(EndTimeMode.SetEndTime) },
            Modifier.weight(1f),
        )
    }
}

@Composable
private fun EndModeButton(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 38.dp)
            .background(if (selected) EndText else EndUnselected, RoundedCornerShape(10.dp))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color.White else EndText,
            style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 13.sp, lineHeight = 17.sp),
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun EndChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Text(
        text,
        color = if (selected) Color.White else EndSecondary,
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
        modifier = Modifier
            .background(if (selected) EndText else Color.White, RoundedCornerShape(14.dp))
            .then(if (selected) Modifier else Modifier.border(1.dp, EndBorder, RoundedCornerShape(14.dp)))
            .clickable(role = Role.RadioButton, onClick = onClick)
            .semantics { this.selected = selected }
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun CalendarCard(
    month: YearMonth,
    today: LocalDate,
    selectedDate: LocalDate,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val cells = remember(month) { EndTimeCalculator.monthCells(month) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(EndPink, RoundedCornerShape(14.dp))
            .border(1.dp, Color(0xFFE5E7EB), RoundedCornerShape(14.dp))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(onClick = onPreviousMonth, modifier = Modifier.size(36.dp)) {
                Text(
                    "‹",
                    color = EndText,
                    fontSize = 25.sp,
                    modifier = Modifier.semantics {
                        contentDescription = "Previous month"
                        role = Role.Button
                    },
                )
            }
            Text(
                month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)),
                color = EndText,
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Bold, fontSize = 14.sp, lineHeight = 18.sp),
            )
            IconButton(onClick = onNextMonth, modifier = Modifier.size(36.dp)) {
                Text(
                    "›",
                    color = EndText,
                    fontSize = 25.sp,
                    modifier = Modifier.semantics {
                        contentDescription = "Next month"
                        role = Role.Button
                    },
                )
            }
        }
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach { day ->
                Text(
                    day,
                    color = EndSecondary,
                    textAlign = TextAlign.Center,
                    style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
                    modifier = Modifier.weight(1f),
                )
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    val enabled = date != null && !date.isBefore(today)
                    CalendarDay(
                        date = date,
                        isToday = date == today,
                        selected = enabled && date == selectedDate,
                        enabled = enabled,
                        onClick = { if (date != null) onDateSelected(date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(
    date: LocalDate?,
    isToday: Boolean,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    val interactionModifier = if (date == null) {
        Modifier
    } else {
        val semanticsModifier = Modifier
            .testTag("end_time_date_${date}")
            .semantics {
                contentDescription = if (isToday) "Today, $date" else date.toString()
                this.selected = selected
                if (!enabled) disabled()
            }
        if (enabled) {
            Modifier
                .clickable(role = Role.Button, onClick = onClick)
                .then(semanticsModifier)
        } else {
            semanticsModifier
        }
    }
    Box(
        modifier = modifier
            .height(48.dp)
            .then(interactionModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (date != null) {
            val shape = RoundedCornerShape(18.dp)
            Text(
                date.dayOfMonth.toString(),
                color = when {
                    !enabled -> EndDisabled
                    selected -> Color.White
                    else -> EndText
                },
                textAlign = TextAlign.Center,
                style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
                modifier = Modifier
                    .size(32.dp)
                    .background(if (selected) EndText else Color.Transparent, shape)
                    .then(
                        if (isToday && !selected) Modifier.border(1.dp, Color.Black, shape)
                        else Modifier,
                    )
                    .padding(top = 8.dp),
            )
        }
    }
}

@Composable
private fun TimeInputRow(
    hourInput: String,
    minuteInput: String,
    meridiem: Meridiem,
    onHourChange: (String) -> Unit,
    onMinuteChange: (String) -> Unit,
    onMeridiemSelected: (Meridiem) -> Unit,
) {
    val keyboardController = LocalSoftwareKeyboardController.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        TimeField(
            value = hourInput,
            onValueChange = onHourChange,
            description = stringResource(R.string.end_time_hour_description),
            modifier = Modifier.weight(1f).testTag("end_time_hour"),
        )
        Text(":", color = EndText, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        TimeField(
            value = minuteInput,
            onValueChange = onMinuteChange,
            description = stringResource(R.string.end_time_minute_description),
            modifier = Modifier.weight(1f).testTag("end_time_minute"),
        )
        Row(Modifier.weight(1.45f).height(43.dp)) {
            Meridiem.entries.forEach { value ->
                val selected = value == meridiem
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxSize()
                        .background(if (selected) EndText else EndUnselected)
                        .clickable(role = Role.RadioButton) {
                            onMeridiemSelected(value)
                            keyboardController?.hide()
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        value.name,
                        color = if (selected) Color.White else EndText,
                        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun TimeField(
    value: String,
    onValueChange: (String) -> Unit,
    description: String,
    modifier: Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = TextStyle(
            fontFamily = Inter,
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp,
            color = EndText,
            textAlign = TextAlign.Center,
        ),
        cursorBrush = Brush.verticalGradient(listOf(EndText, EndText)),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
        modifier = modifier
            .height(43.dp)
            .background(Color(0xFFF9FAFB), RoundedCornerShape(10.dp))
            .border(1.dp, EndBorder, RoundedCornerShape(10.dp))
            .semantics { contentDescription = description },
        decorationBox = { inner -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { inner() } },
    )
}

@Composable
private fun SummaryCard(selectedInstant: Instant?, zoneId: ZoneId) {
    val formatted = selectedInstant?.let {
        DateTimeFormatter.ofPattern("EEE, MMM d, yyyy · h:mm a", Locale.US)
            .withZone(zoneId)
            .format(it)
    } ?: "—"
    val label: AnnotatedString = buildAnnotatedString {
        append("Ends ")
        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(formatted) }
    }
    Text(
        label,
        color = EndText,
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 18.sp),
        modifier = Modifier
            .fillMaxWidth()
            .background(EndPink, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 11.dp),
    )
}

@Composable
private fun EndSectionLabel(text: String) {
    Text(
        text,
        color = EndText,
        style = TextStyle(fontFamily = Inter, fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    )
}

@Composable
private fun EndTimeQuickPick.label(): String = stringResource(
    when (this) {
        EndTimeQuickPick.Today -> R.string.end_time_today
        EndTimeQuickPick.Tomorrow -> R.string.end_time_tomorrow
        EndTimeQuickPick.InThreeDays -> R.string.end_time_in_three_days
        EndTimeQuickPick.InOneWeek -> R.string.end_time_in_one_week
        EndTimeQuickPick.InTwoWeeks -> R.string.end_time_in_two_weeks
    },
)
