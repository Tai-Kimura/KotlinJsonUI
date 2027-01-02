package com.kotlinjsonui.components

import com.kotlinjsonui.core.jsonUILetterSpacing
import com.kotlinjsonui.core.jsonUILineHeight
import com.kotlinjsonui.core.jsonUIFontSize
import com.kotlinjsonui.core.AppLocale
import com.kotlinjsonui.core.DateFormats
import com.kotlinjsonui.core.DateSelectBoxValue
import androidx.compose.foundation.background
import com.kotlinjsonui.core.Configuration
import com.kotlinjsonui.core.ResolvedFont
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.gestures.snapping.SnapPosition
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.res.painterResource
import com.kotlinjsonui.R
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.launch
import java.util.*

/**
 * A date/time selection component for KotlinJsonUI
 * 
 * @param value The currently selected date value (ISO 8601 format)
 * @param onValueChange Callback when a new value is selected
 * @param datePickerMode Mode of picker: "date", "time", "dateAndTime"
 * @param datePickerStyle Style of date picker: "wheels", "inline", "compact", "graphical"
 * @param dateFormat Format string for displaying the date
 * @param minuteInterval Interval for minute selection (e.g., 15 for 15-minute intervals)
 * @param minimumDate Minimum selectable date (ISO 8601 format)
 * @param maximumDate Maximum selectable date (ISO 8601 format)
 * @param modifier Modifier for the component
 * @param placeholder Optional placeholder text when no value is selected
 * @param enabled Whether the component is enabled
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateSelectBox(
    value: String,
    onValueChange: (String) -> Unit,
    datePickerMode: String = "date",
    datePickerStyle: String = "compact",
    dateFormat: String = "yyyy-MM-dd",
    minuteInterval: Int = 1,
    minimumDate: String? = null,
    maximumDate: String? = null,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    enabled: Boolean = true,
    backgroundColor: Color = Color.White,
    borderColor: Color = Color(0xFFCCCCCC),
    textColor: Color = Color.Black,
    hintColor: Color = Color(0xFF999999),
    cornerRadius: Number = 8,
    fontSize: Number = 16,
    fontWeight: FontWeight = FontWeight.Normal,
    /**
     * The app's font for the text (Configuration.Font.resolve of the component's FontSpec): its family, weight,
     * size and style win where it gives one; null, or a null slot, draws [fontSize] / [fontWeight] as before.
     */
    resolvedFont: ResolvedFont? = null,
    /** Whether the text follows the system text size (null: Configuration.Font.scaling); see FontScaling. */
    fontScaling: Boolean? = null,
    /** At most fontSize × this when following (null: Configuration.Font.maxScale); see FontScaling. */
    maxFontScale: Float? = null,
    /** The select's own padding (SelectBoxDefaults: 12 dp at the sides, none above and below). */
    contentPadding: PaddingValues = SelectBoxDefaults.contentPadding,
    /** The arrow when the layout styles it (caretAttributes); null draws the chevron. */
    caret: SelectBoxCaret? = null,
    sheetBackgroundColor: Color = Configuration.DatePicker.defaultSheetBackgroundColor,
    sheetTextColor: Color = Configuration.DatePicker.defaultSheetTextColor,
    sheetTitle: String? = null,
    cancelButtonText: String? = null,
    doneButtonText: String? = null,
    /** The background while not [enabled] (`disabledBackground`). Null, or Unspecified, keeps [backgroundColor]. */
    disabledBackgroundColor: Color? = null
) {
    var showBottomSheet by remember { mutableStateOf(false) }
    val sheetState = rememberJsonUISheetState() // Always expand to full height
    val scope = rememberCoroutineScope()
    
    // Parse the current date/time value
    val calendar = remember { Calendar.getInstance() }
    // The label in the app's language; the bound value in Locale.ROOT (DateFormats).
    val displayLocale = AppLocale.current()
    val dateFormatter = remember(dateFormat, displayLocale) { DateFormats.display(dateFormat, displayLocale) }
    
    // The bound value's pattern. The component writes this form back in
    // Locale.ROOT and reads it the same way; a value in the label's form (one
    // an app keeps as the text it shows) reads in the app's language, then
    // the device's — the language a label was written in before 2.43.3.
    fun readValue(text: String): Date? =
        DateSelectBoxValue.readValue(text, datePickerMode, dateFormat, displayLocale)

    // Parse current value if not empty
    LaunchedEffect(value) {
        if (value.isNotEmpty()) {
            readValue(value)?.let { calendar.time = it }
        }
    }
    
    // Format display text
    val displayText = remember(value, dateFormat, displayLocale) {
        if (value.isEmpty()) {
            ""
        } else {
            readValue(value)?.let { dateFormatter.format(it) } ?: value
        }
    }
    
    // Parse min/max dates: read as the value is (DateSelectBoxValue.readBound);
    // one that does not read is today, as before. They were read as yyyy-MM-dd
    // whatever the mode, so a time picker's "22:00" was never read.
    val minCalendar = remember(minimumDate, datePickerMode, dateFormat, displayLocale) {
        minimumDate?.let {
            Calendar.getInstance().apply {
                try {
                    time = DateSelectBoxValue.readBound(it, datePickerMode, dateFormat, displayLocale) ?: Date()
                } catch (e: Exception) {
                    // Invalid date format
                }
            }
        }
    }
    
    // A time field's bounds: that time on the day being picked, so minutes of
    // the day; applied when the pick is confirmed (DateSelectBoxValue.timeRange).
    val timeRange = remember(minimumDate, maximumDate, dateFormat, displayLocale) {
        DateSelectBoxValue.timeRange(minimumDate, maximumDate, dateFormat, displayLocale)
    }

    val maxCalendar = remember(maximumDate, datePickerMode, dateFormat, displayLocale) {
        maximumDate?.let {
            Calendar.getInstance().apply {
                try {
                    time = DateSelectBoxValue.readBound(it, datePickerMode, dateFormat, displayLocale) ?: Date()
                } catch (e: Exception) {
                    // Invalid date format
                }
            }
        }
    }
    
    // Choose icon based on mode
    val iconRes = when (datePickerMode) {
        "time" -> R.drawable.ic_schedule
        else -> R.drawable.ic_date_range
    }
    
    // Custom SelectBox field
    // The select is as tall as its layout says: a fixed height (the text centred, as before), or, with wrapContent
    // or no height, its content and paddings — a value folded to 2 lines grows it. No height of its own (ticket
    // kjui-selectbox-fixed-56dp-ignores-wrap-content-height: .height(56.dp) after the caller's modifier won).
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { 
                // The sheet opens on the bound value: what the wheels held when the sheet was
                // cancelled (or dismissed) last time is not kept.
                if (value.isNotEmpty()) {
                    readValue(value)?.let { calendar.time = it }
                } else {
                    calendar.timeInMillis = System.currentTimeMillis()
                }
                showBottomSheet = true
            }
            .border(
                width = 1.dp,
                color = if (enabled) borderColor else borderColor.copy(alpha = 0.38f),
                shape = RoundedCornerShape(cornerRadius.toFloat().dp)
            )
            .background(
                color = selectBoxBackground(enabled, backgroundColor, disabledBackgroundColor),
                shape = RoundedCornerShape(cornerRadius.toFloat().dp)
            )
    ) {
        // As SelectBox: text, 8 dp, the arrow's box (a chevron, as the three faces draw a select's arrow;
        // the app's own picture through caretAttributes); the end padding is the edge-to-box distance.
        val layoutDirection = androidx.compose.ui.platform.LocalLayoutDirection.current
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    start = contentPadding.calculateStartPadding(layoutDirection),
                    top = contentPadding.calculateTopPadding(),
                    end = selectBoxRowEnd(caret, contentPadding.calculateEndPadding(layoutDirection)),
                    bottom = contentPadding.calculateBottomPadding()
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (displayText.isNotEmpty()) displayText else (placeholder ?: ""),
                color = if (displayText.isNotEmpty()) textColor else hintColor,
                fontSize = jsonUIFontSize(resolvedFont?.size ?: fontSize.toFloat().sp, fontScaling, maxFontScale),
                fontFamily = resolvedFont?.family,
                fontStyle = resolvedFont?.style,
                letterSpacing = jsonUILetterSpacing(fontScaling, maxFontScale),
                lineHeight = jsonUILineHeight(jsonUIFontSize(resolvedFont?.size ?: fontSize.toFloat().sp, fontScaling, maxFontScale), fontScaling, maxFontScale),
                fontWeight = resolvedFont?.weight ?: fontWeight,
                modifier = Modifier.weight(1f)
            )
            SelectBoxArrow(caret, defaultTint = textColor)
        }
    }
    
    // Bottom Sheet with picker
    if (showBottomSheet) {
        // Ensure sheet is fully expanded when shown
        LaunchedEffect(showBottomSheet) {
            sheetState.expand()
        }
        
        ModalBottomSheet(
            onDismissRequest = { 
                scope.launch {
                    sheetState.hide()
                    showBottomSheet = false
                }
            },
            sheetState = sheetState,
            shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp),
            containerColor = sheetBackgroundColor,
            contentColor = sheetTextColor,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .wrapContentHeight()
                    .navigationBarsPadding()  // Proper padding for navigation bar
                    .padding(bottom = 16.dp)
                    // The sheet is its own window: re-enable testTag -> resource-id
                    // mapping so UI-test drivers (UIAutomator) can find the
                    // kjui_x7q_* elements inside it.
                    .semantics { testTagsAsResourceId = true }
            ) {
                when (datePickerMode) {
                    "time" -> {
                        // Time picker
                        if (datePickerStyle == "wheels") {
                            // iOS-style wheel time picker
                            Text(
                                text = sheetTitle ?: sheetString(R.string.kjui_sheet_select_time),
                                style = sheetFontScaled(sheetTextStyle(
                                    MaterialTheme.typography.titleMedium,
                                    Configuration.DatePicker.sheetFontFamily,
                                    Configuration.DatePicker.sheetTitleFontSize,
                                    null
                                )),
                                color = sheetTextColor,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(vertical = 16.dp)
                            )
                            
                            HorizontalDivider(color = sheetTextColor.copy(alpha = 0.12f))
                            
                            TimeWheelPicker(
                                selectedTime = calendar,
                                onTimeSelected = { hour, minute ->
                                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                                    calendar.set(Calendar.MINUTE, minute)
                                },
                                minuteInterval = minuteInterval,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                textColor = sheetTextColor
                            )

                            // Confirm and Cancel buttons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_cancel"),
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                ) {
                                    Text(
                                        text = cancelButtonText ?: sheetString(R.string.kjui_sheet_cancel),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                }

                                Button(
                                    onClick = {
                                        // The wheel offers every time; a time outside
                                        // minimumDate / maximumDate is written as the nearer end.
                                        val (hour, minute) = DateSelectBoxValue.clampTime(
                                            calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), timeRange
                                        )
                                        calendar.set(Calendar.HOUR_OF_DAY, hour)
                                        calendar.set(Calendar.MINUTE, minute)
                                        val newValue = DateFormats.value("HH:mm").format(calendar.time)
                                        onValueChange(newValue)
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_done"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Configuration.DatePicker.SheetButton.defaultButtonBackgroundColor,
                                        contentColor = Configuration.DatePicker.SheetButton.defaultButtonTextColor
                                    )
                                ) {
                                    Text(
                                        text = doneButtonText ?: sheetString(R.string.kjui_sheet_confirm),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultButtonTextColor
                                    )
                                }
                            }
                        } else {
                            // Default time picker in sheet
                            Text(
                                text = sheetTitle ?: sheetString(R.string.kjui_sheet_select_time),
                                style = sheetFontScaled(sheetTextStyle(
                                    MaterialTheme.typography.titleMedium,
                                    Configuration.DatePicker.sheetFontFamily,
                                    Configuration.DatePicker.sheetTitleFontSize,
                                    null
                                )),
                                color = sheetTextColor,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(vertical = 16.dp)
                            )
                            
                            HorizontalDivider(color = sheetTextColor.copy(alpha = 0.12f))
                            
                            // Use wheel picker as default for time
                            TimeWheelPicker(
                                selectedTime = calendar,
                                onTimeSelected = { hour, minute ->
                                    calendar.set(Calendar.HOUR_OF_DAY, hour)
                                    calendar.set(Calendar.MINUTE, minute)
                                },
                                minuteInterval = minuteInterval,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                textColor = sheetTextColor
                            )

                            // Confirm and Cancel buttons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_cancel"),
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                ) {
                                    Text(
                                        text = cancelButtonText ?: sheetString(R.string.kjui_sheet_cancel),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                }

                                Button(
                                    onClick = {
                                        // The wheel offers every time; a time outside
                                        // minimumDate / maximumDate is written as the nearer end.
                                        val (hour, minute) = DateSelectBoxValue.clampTime(
                                            calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE), timeRange
                                        )
                                        calendar.set(Calendar.HOUR_OF_DAY, hour)
                                        calendar.set(Calendar.MINUTE, minute)
                                        val newValue = DateFormats.value("HH:mm").format(calendar.time)
                                        onValueChange(newValue)
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_done"),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Configuration.DatePicker.SheetButton.defaultButtonBackgroundColor,
                                        contentColor = Configuration.DatePicker.SheetButton.defaultButtonTextColor
                                    )
                                ) {
                                    Text(
                                        text = doneButtonText ?: sheetString(R.string.kjui_sheet_confirm),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultButtonTextColor
                                    )
                                }
                            }
                        }
                    }
                    
                    "dateAndTime" -> {
                        // Date and time picker
                        if (datePickerStyle == "wheels") {
                            // iOS-style wheel date/time picker
                            Text(
                                text = sheetTitle ?: sheetString(R.string.kjui_sheet_select_date_and_time),
                                style = sheetFontScaled(sheetTextStyle(
                                    MaterialTheme.typography.titleMedium,
                                    Configuration.DatePicker.sheetFontFamily,
                                    Configuration.DatePicker.sheetTitleFontSize,
                                    null
                                )),
                                color = sheetTextColor,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(vertical = 16.dp)
                            )

                            HorizontalDivider(color = sheetTextColor.copy(alpha = 0.12f))

                            DateTimeWheelPicker(
                                selectedDateTime = calendar,
                                onDateTimeSelected = { year, month, day, hour, minute ->
                                    calendar.set(year, month, day, hour, minute)
                                },
                                minDate = minCalendar,
                                maxDate = maxCalendar,
                                minuteInterval = minuteInterval,
                                dateFormat = dateFormat,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                textColor = sheetTextColor
                            )

                            // Confirm and Cancel buttons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_cancel"),
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                ) {
                                    Text(
                                        text = cancelButtonText ?: sheetString(R.string.kjui_sheet_cancel),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                }

                                Button(
                                    onClick = {
                                        // A value that came in outside minimumDate / maximumDate is written as the
                                        // nearer end, as the wheels show it; the time as it is.
                                        PickerDayRange.clampInto(calendar, minCalendar, maxCalendar)
                                        val newValue = DateFormats.value("yyyy-MM-dd HH:mm").format(calendar.time)
                                        onValueChange(newValue)
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_done")
                                ) {
                                    Text(
                                        text = doneButtonText ?: sheetString(R.string.kjui_sheet_confirm),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultButtonTextColor
                                    )
                                }
                            }
                        } else {
                            // Default date/time picker in sheet
                            Text(
                                text = sheetTitle ?: sheetString(R.string.kjui_sheet_select_date_and_time),
                                style = sheetFontScaled(sheetTextStyle(
                                    MaterialTheme.typography.titleMedium,
                                    Configuration.DatePicker.sheetFontFamily,
                                    Configuration.DatePicker.sheetTitleFontSize,
                                    null
                                )),
                                color = sheetTextColor,
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(vertical = 16.dp)
                            )

                            HorizontalDivider(color = sheetTextColor.copy(alpha = 0.12f))

                            // Use wheel picker as default for date/time
                            DateTimeWheelPicker(
                                selectedDateTime = calendar,
                                onDateTimeSelected = { year, month, day, hour, minute ->
                                    calendar.set(year, month, day, hour, minute)
                                },
                                minDate = minCalendar,
                                maxDate = maxCalendar,
                                minuteInterval = minuteInterval,
                                dateFormat = dateFormat,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 16.dp),
                                textColor = sheetTextColor
                            )

                            // Confirm and Cancel buttons
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly
                            ) {
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_cancel"),
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                ) {
                                    Text(
                                        text = cancelButtonText ?: sheetString(R.string.kjui_sheet_cancel),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                    )
                                }

                                Button(
                                    onClick = {
                                        // A value that came in outside minimumDate / maximumDate is written as the
                                        // nearer end, as the wheels show it; the time as it is.
                                        PickerDayRange.clampInto(calendar, minCalendar, maxCalendar)
                                        val newValue = DateFormats.value("yyyy-MM-dd HH:mm").format(calendar.time)
                                        onValueChange(newValue)
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    modifier = Modifier.weight(1f).testTag("kjui_x7q_done")
                                ) {
                                    Text(
                                        text = doneButtonText ?: sheetString(R.string.kjui_sheet_confirm),
                                        fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                        letterSpacing = jsonUILetterSpacing(),
                                        lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                        fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                        fontFamily = Configuration.DatePicker.sheetFontFamily,
                                        color = Configuration.DatePicker.SheetButton.defaultButtonTextColor
                                    )
                                }
                            }
                        }
                    }

                    else -> {
                        // Date picker (default)
                        when (datePickerStyle) {
                            "wheels" -> {
                                // iOS-style wheel date picker
                                Text(
                                    text = sheetTitle ?: sheetString(R.string.kjui_sheet_select_date),
                                    style = MaterialTheme.typography.titleMedium,
                                    color = sheetTextColor,
                                    modifier = Modifier
                                        .align(Alignment.CenterHorizontally)
                                        .padding(vertical = 16.dp)
                                )

                                HorizontalDivider()

                                DateWheelPicker(
                                    selectedDate = calendar,
                                    onDateSelected = { year, month, day ->
                                        calendar.set(year, month, day)
                                    },
                                    minDate = minCalendar,
                                    maxDate = maxCalendar,
                                    dateFormat = dateFormat,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 16.dp),
                                    textColor = sheetTextColor
                                )

                                // Confirm and Cancel buttons
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    TextButton(
                                        onClick = {
                                            scope.launch {
                                                sheetState.hide()
                                                showBottomSheet = false
                                            }
                                        },
                                        modifier = Modifier.weight(1f).testTag("kjui_x7q_cancel")
                                    ) {
                                        Text(
                                            text = cancelButtonText ?: sheetString(R.string.kjui_sheet_cancel),
                                            fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                            letterSpacing = jsonUILetterSpacing(),
                                            lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                            fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                            color = Configuration.DatePicker.SheetButton.defaultCancelButtonTextColor
                                        )
                                    }

                                    Button(
                                        onClick = {
                                            // A value that came in outside minimumDate / maximumDate is written as
                                            // the nearer end, as the wheels show it.
                                            PickerDayRange.clampInto(calendar, minCalendar, maxCalendar)
                                            val newValue = DateFormats.value("yyyy-MM-dd").format(calendar.time)
                                            onValueChange(newValue)
                                            scope.launch {
                                                sheetState.hide()
                                                showBottomSheet = false
                                            }
                                        },
                                        modifier = Modifier.weight(1f).testTag("kjui_x7q_done")
                                    ) {
                                        Text(
                                            text = doneButtonText ?: sheetString(R.string.kjui_sheet_confirm),
                                            fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                                            letterSpacing = jsonUILetterSpacing(),
                                            lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                                            fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                                            color = Configuration.DatePicker.SheetButton.defaultButtonTextColor
                                        )
                                    }
                                }
                            }

                            "graphical", "inline" -> {
                                // Material3 DatePicker
                                DateCalendarPicker(
                                    title = sheetTitle,
                                    doneButtonText = doneButtonText,
                                    selectedDate = calendar,
                                    onDateSelected = { year, month, day ->
                                        calendar.set(year, month, day)
                                        val newValue = DateFormats.value("yyyy-MM-dd").format(calendar.time)
                                        onValueChange(newValue)
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    minDate = minCalendar,
                                    maxDate = maxCalendar,
                                    dateFormat = dateFormat,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    sheetTextColor = sheetTextColor,
                                    sheetBackgroundColor = sheetBackgroundColor
                                )
                            }
                            
                            else -> {
                                // Default: calendar picker in sheet
                                DateCalendarPicker(
                                    title = sheetTitle,
                                    doneButtonText = doneButtonText,
                                    selectedDate = calendar,
                                    onDateSelected = { year, month, day ->
                                        calendar.set(year, month, day)
                                        val newValue = DateFormats.value("yyyy-MM-dd").format(calendar.time)
                                        onValueChange(newValue)
                                        scope.launch {
                                            sheetState.hide()
                                            showBottomSheet = false
                                        }
                                    },
                                    minDate = minCalendar,
                                    maxDate = maxCalendar,
                                    dateFormat = dateFormat,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    sheetTextColor = sheetTextColor,
                                    sheetBackgroundColor = sheetBackgroundColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}


/**
 * Date wheel picker component (iOS-style spinner). The wheels list the days in minDate..maxDate alone: in its first and
 * last year the months, in its first and last month the days, are cut to it. A year or a month the user turns to that
 * leaves the month or the day outside its rows moves it to the nearer row, in the one report of that turn.
 */
@Composable
fun DateWheelPicker(
    selectedDate: Calendar,
    onDateSelected: (year: Int, month: Int, day: Int) -> Unit,
    minDate: Calendar? = null,
    maxDate: Calendar? = null,
    dateFormat: String,
    modifier: Modifier = Modifier,
    textColor: Color = Configuration.DatePicker.defaultSheetTextColor,
    enableTestTags: Boolean = true
) {
    // A value outside the bounds opens on the nearer end; nothing is reported until the user moves a wheel.
    val opening = remember {
        PickerDayRange.clamp(selectedDate.get(Calendar.YEAR), selectedDate.get(Calendar.MONTH),
            selectedDate.get(Calendar.DAY_OF_MONTH), minDate, maxDate)
    }
    var selectedYear by remember { mutableStateOf(opening.first) }
    var selectedMonth by remember { mutableStateOf(opening.second) }
    var selectedDay by remember { mutableStateOf(opening.third) }

    val years = remember { PickerDayRange.years(Calendar.getInstance().get(Calendar.YEAR), minDate, maxDate) }
    val months = PickerDayRange.months(selectedYear, minDate, maxDate)
    val days = PickerDayRange.days(selectedYear, selectedMonth, minDate, maxDate)

    fun turnTo(year: Int, month: Int, day: Int) {
        selectedYear = year
        selectedMonth = month.nearestIn(PickerDayRange.months(year, minDate, maxDate))
        selectedDay = day.nearestIn(PickerDayRange.days(year, selectedMonth, minDate, maxDate))
        onDateSelected(selectedYear, selectedMonth, selectedDay)
    }

    // Determine month format based on dateFormat string
    val monthNames = if (dateFormat.contains("MM月") || dateFormat.contains("月")) {
        listOf("1月", "2月", "3月", "4月", "5月", "6月",
               "7月", "8月", "9月", "10月", "11月", "12月")
    } else {
        listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun",
               "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        // Year spinner
        NumberPicker(
            value = selectedYear,
            onValueChange = { turnTo(it, selectedMonth, selectedDay) },
            range = years,
            label = sheetString(R.string.kjui_sheet_year),
            modifier = Modifier.weight(1f),
            textColor = textColor,
            testTagPrefix = if (enableTestTags) "kjui_x7q_year" else null
        )

        // Month spinner (uses 1-12 for testTag instead of 0-11)
        NumberPicker(
            value = selectedMonth,
            onValueChange = { turnTo(selectedYear, it, selectedDay) },
            range = months,
            labels = months.map { monthNames[it] },
            label = sheetString(R.string.kjui_sheet_month),
            modifier = Modifier.weight(1f),
            textColor = textColor,
            testTagPrefix = if (enableTestTags) "kjui_x7q_month" else null
        )

        // Day spinner
        NumberPicker(
            value = selectedDay,
            onValueChange = { turnTo(selectedYear, selectedMonth, it) },
            range = days,
            label = sheetString(R.string.kjui_sheet_day),
            modifier = Modifier.weight(1f),
            textColor = textColor,
            testTagPrefix = if (enableTestTags) "kjui_x7q_day" else null
        )
    }
}

/**
 * Time wheel picker component (iOS-style spinner)
 */
@Composable
fun TimeWheelPicker(
    selectedTime: Calendar,
    onTimeSelected: (hour: Int, minute: Int) -> Unit,
    minuteInterval: Int = 1,
    modifier: Modifier = Modifier,
    textColor: Color = Configuration.DatePicker.defaultSheetTextColor,
    enableTestTags: Boolean = true
) {
    val hours = (0..23).toList()
    val minutes = (0..59 step minuteInterval.coerceAtLeast(1)).toList()

    var selectedHour by remember { mutableStateOf(selectedTime.get(Calendar.HOUR_OF_DAY)) }
    // A minute between the interval's steps opens on the nearest step (as UIDatePicker does);
    // nothing is reported until the user moves a wheel.
    var selectedMinute by remember {
        mutableStateOf(selectedTime.get(Calendar.MINUTE).let { m -> minutes.minByOrNull { kotlin.math.abs(it - m) } ?: m })
    }

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.SpaceEvenly
    ) {
        // Hour spinner
        NumberPicker(
            value = selectedHour,
            onValueChange = {
                selectedHour = it
                onTimeSelected(it, selectedMinute)
            },
            range = hours,
            label = sheetString(R.string.kjui_sheet_hour),
            modifier = Modifier.weight(1f),
            textColor = textColor,
            testTagPrefix = if (enableTestTags) "kjui_x7q_hour" else null
        )

        // Minute spinner
        NumberPicker(
            value = selectedMinute,
            onValueChange = {
                selectedMinute = it
                onTimeSelected(selectedHour, it)
            },
            range = minutes,
            label = sheetString(R.string.kjui_sheet_minute),
            modifier = Modifier.weight(1f),
            textColor = textColor,
            testTagPrefix = if (enableTestTags) "kjui_x7q_minute" else null
        )
    }
}

/**
 * Date and time wheel picker component
 */
@Composable
fun DateTimeWheelPicker(
    selectedDateTime: Calendar,
    onDateTimeSelected: (year: Int, month: Int, day: Int, hour: Int, minute: Int) -> Unit,
    minDate: Calendar? = null,
    maxDate: Calendar? = null,
    minuteInterval: Int = 1,
    dateFormat: String,
    modifier: Modifier = Modifier,
    textColor: Color = Configuration.DatePicker.defaultSheetTextColor
) {
    Column(modifier = modifier) {
        DateWheelPicker(
            selectedDate = selectedDateTime,
            onDateSelected = { year, month, day ->
                onDateTimeSelected(
                    year, month, day,
                    selectedDateTime.get(Calendar.HOUR_OF_DAY),
                    selectedDateTime.get(Calendar.MINUTE)
                )
            },
            minDate = minDate,
            maxDate = maxDate,
            dateFormat = dateFormat,
            modifier = Modifier.fillMaxWidth(),
            textColor = textColor
        )
        
        Spacer(modifier = Modifier.height(16.dp))
        
        TimeWheelPicker(
            selectedTime = selectedDateTime,
            onTimeSelected = { hour, minute ->
                onDateTimeSelected(
                    selectedDateTime.get(Calendar.YEAR),
                    selectedDateTime.get(Calendar.MONTH),
                    selectedDateTime.get(Calendar.DAY_OF_MONTH),
                    hour, minute
                )
            },
            minuteInterval = minuteInterval,
            modifier = Modifier.fillMaxWidth(),
            textColor = textColor
        )
    }
}

/** A wheel's box and each row's height: the selected row lies between the two lines, PICKER_ROW apart. */
internal val PICKER_BOX = 150.dp
internal val PICKER_ROW = 40.dp

/** The row (index into the wheel's values) whose middle is nearest the middle of the wheel. */
internal fun pickerCenterRow(info: LazyListLayoutInfo, count: Int): LazyListItemInfo? {
    val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
    return info.visibleItemsInfo.filter { it.index in 0 until count }
        .minByOrNull { kotlin.math.abs(it.offset + it.size / 2 - center) }
}

/**
 * Simple number picker component with scrollable list
 */
@Composable
fun NumberPicker(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: List<Int>,
    labels: List<String>? = null,
    label: String? = null,
    modifier: Modifier = Modifier,
    textColor: Color = Configuration.DatePicker.defaultSheetTextColor,
    testTagPrefix: String? = null
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = textColor
            )
        }
        
        Box(
            modifier = Modifier
                .height(PICKER_BOX)
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            // Use LazyColumn for scrollable list. Every row is PICKER_ROW tall and the list is padded by half the
            // box less half a row, so a row whose top is at the list's top (firstVisibleItemScrollOffset 0) sits
            // between the two lines; range[i] is item i.
            val listState = rememberLazyListState(initialFirstVisibleItemIndex = range.indexOf(value).coerceAtLeast(0))
            val currentIndex = range.indexOf(value)
            val latestOnValueChange by rememberUpdatedState(onValueChange)
            val latestRange by rememberUpdatedState(range)

            // Report only when a scroll the user started (a drag, and its fling) has stopped: opening on the
            // value is not the user's and reports nothing. The value is the row nearest the middle of the wheel,
            // read from the rows' positions (the row the fling snapped to), so either end can be reached.
            // Set by the user's first drag or tap; opening on the value sets nothing.
            val byUser = remember { BooleanArray(1) }
            val scope = rememberCoroutineScope()
            // Other rows (the days of another month): the value's row is put between the lines before the next
            // measure. It is no scroll, so it reports nothing. A wheel still turning is left to stop on a row by itself.
            val placed = remember { arrayOf(range) }
            SideEffect {
                if (placed[0] != range) {
                    placed[0] = range
                    if (!listState.isScrollInProgress) listState.requestScrollToItem(currentIndex.coerceAtLeast(0))
                }
            }
            LaunchedEffect(listState) {
                launch {
                    listState.interactionSource.interactions.collect { if (it is DragInteraction.Start) byUser[0] = true }
                }
                // A tapped row scrolls to the middle and is reported here, at the stop, as a drag's row is.
                // Every stop after the user's first drag or tap reports (a drag and its fling can stop in between; the
                // last report is the row the fling snapped to). Before any drag nothing is reported.
                snapshotFlow { listState.isScrollInProgress }.collect { scrolling ->
                    if (scrolling || !byUser[0]) return@collect
                    val nearest = pickerCenterRow(listState.layoutInfo, latestRange.size) ?: return@collect
                    // No scroll from here: the snap fling places the row, and a scroll started in this collector
                    // would be cancelled by the user's next drag and end the collector with it.
                    latestOnValueChange(latestRange[nearest.index])
                }
            }
            
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                contentPadding = PaddingValues(vertical = (PICKER_BOX - PICKER_ROW) / 2),
                // A fling ends with one row between the two lines.
                flingBehavior = rememberSnapFlingBehavior(listState, SnapPosition.Center)
            ) {
                itemsIndexed(range) { index, item ->
                    val isSelected = item == value
                    val distance = kotlin.math.abs(index - currentIndex)
                    Box(
                        modifier = Modifier
                            .height(PICKER_ROW)
                            .fillMaxWidth()
                            .then(
                                if (testTagPrefix != null) Modifier.testTag("${testTagPrefix}_$item")
                                else Modifier
                            )
                            // A tap moves the row between the two lines; the stop reports it (above), so the value
                            // is given once and always for the row in the middle.
                            .clickable {
                                byUser[0] = true
                                scope.launch { listState.animateScrollToItem(index) }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = labels?.getOrNull(index) ?: item.toString().padStart(2, '0'),
                            style = when {
                                isSelected -> MaterialTheme.typography.headlineMedium
                                distance == 1 -> MaterialTheme.typography.titleMedium
                                else -> MaterialTheme.typography.bodyLarge
                            },
                            maxLines = 1,
                            color = if (isSelected) {
                                textColor
                            } else {
                                textColor.copy(
                                    alpha = when (distance) {
                                        1 -> 0.6f
                                        2 -> 0.4f
                                        else -> 0.3f
                                    }
                                )
                            }
                        )
                    }
                }
            }
            
            // Add selection indicator lines
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(PICKER_ROW)
                    .align(Alignment.Center)
            ) {
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.TopCenter),
                    color = textColor.copy(alpha = 0.2f),
                    thickness = 1.dp
                )
                HorizontalDivider(
                    modifier = Modifier.align(Alignment.BottomCenter),
                    color = textColor.copy(alpha = 0.2f),
                    thickness = 1.dp
                )
            }
        }
    }
}

/**
 * The day material3's DatePicker holds, as it holds it: the millis of that day's 00:00 in UTC
 * (`initialSelectedDateMillis`, `selectedDateMillis`). The box's own Calendar is in the device's time zone, and its
 * millis were handed over and read back as they were, so the day moved by the zone: east of UTC (Asia/Tokyo) the
 * calendar opened on the day before and Select alone moved the value a day back; west of UTC (America/Los_Angeles)
 * the day pressed came back as the day before (ticket 2026-11-24-kjui-dateselectbox-calendar-shifts-the-day-by-the-
 * time-zone). Only the year, month and day cross, in UTC both ways.
 */
internal object PickerDayMillis {
    private val utc: TimeZone = TimeZone.getTimeZone("UTC")

    /** The UTC 00:00 millis of [local]'s own year, month and day. */
    fun of(local: Calendar): Long = Calendar.getInstance(utc).apply {
        clear()
        set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
    }.timeInMillis

    /** (year, month 0-based, day) of the picker's [millis], read in UTC. */
    fun day(millis: Long): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(utc).apply { timeInMillis = millis }
        return Triple(cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH))
    }
}

/**
 * minimumDate / maximumDate by the day, in the device's time zone (ticket kjui-date-selectbox-calendar-ignores-
 * maximum-date-within-the-year): the calendar offered every day of the bounds' years and the date wheels wrote any
 * day, so a day after maximumDate (or before minimumDate) in the boundary year could be confirmed. A day is compared
 * by its local year, month and day; the calendar's UTC millis are read by PickerDayMillis.day first. A minimum
 * later than its maximum applies no bound, as timeRange does for a time field.
 */
internal object PickerDayRange {
    private fun key(year: Int, month: Int, day: Int): Int = year * 10000 + month * 100 + day
    private fun key(c: Calendar): Int = key(c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))

    private fun month(c: Calendar): Int = c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)

    private fun bounds(min: Calendar?, max: Calendar?): Pair<Calendar?, Calendar?> =
        if (min != null && max != null && key(min) > key(max)) null to null else min to max

    /** Whether the day (year, month 0-based, day) is inside min..max. */
    fun contains(year: Int, month: Int, day: Int, min: Calendar?, max: Calendar?): Boolean {
        val (lo, hi) = bounds(min, max)
        val k = key(year, month, day)
        return (lo == null || k >= key(lo)) && (hi == null || k <= key(hi))
    }

    /** Whether the material3 picker's day ([utcMillis], UTC 00:00) is inside min..max. */
    fun selectable(utcMillis: Long, min: Calendar?, max: Calendar?): Boolean {
        val (y, m, d) = PickerDayMillis.day(utcMillis)
        return contains(y, m, d, min, max)
    }

    fun yearSelectable(year: Int, min: Calendar?, max: Calendar?): Boolean {
        val (lo, hi) = bounds(min, max)
        return (lo == null || year >= lo.get(Calendar.YEAR)) && (hi == null || year <= hi.get(Calendar.YEAR))
    }

    /** The years a wheel lists: the bounds' own, a hundred from [current] where there is none. */
    fun years(current: Int, min: Calendar?, max: Calendar?): List<Int> {
        val (lo, hi) = bounds(min, max)
        return ((lo?.get(Calendar.YEAR) ?: (current - 100))..(hi?.get(Calendar.YEAR) ?: (current + 100))).toList()
    }

    /** The months (0-based) of [year] with a day inside min..max; all of them for a year with none. */
    fun months(year: Int, min: Calendar?, max: Calendar?): List<Int> {
        val (lo, hi) = bounds(min, max)
        return (0..11).filter { m ->
            (lo == null || year * 12 + m >= month(lo)) && (hi == null || year * 12 + m <= month(hi))
        }.ifEmpty { (0..11).toList() }
    }

    /** The days of [year]'s [month] (0-based) inside min..max; all of them for a month with none. */
    fun days(year: Int, month: Int, min: Calendar?, max: Calendar?): List<Int> {
        val all = (1..Calendar.getInstance().apply { clear(); set(year, month, 1) }
            .getActualMaximum(Calendar.DAY_OF_MONTH)).toList()
        return all.filter { contains(year, month, it, min, max) }.ifEmpty { all }
    }

    /** The day (year, month 0-based, day) moved to the nearer end when it is outside min..max. */
    fun clamp(year: Int, month: Int, day: Int, min: Calendar?, max: Calendar?): Triple<Int, Int, Int> {
        val (lo, hi) = bounds(min, max)
        val k = key(year, month, day)
        val end = when {
            lo != null && k < key(lo) -> lo
            hi != null && k > key(hi) -> hi
            else -> return Triple(year, month, day)
        }
        return Triple(end.get(Calendar.YEAR), end.get(Calendar.MONTH), end.get(Calendar.DAY_OF_MONTH))
    }

    /** [calendar]'s day moved into min..max; its time of day is kept. */
    fun clampInto(calendar: Calendar, min: Calendar?, max: Calendar?) {
        val (y, m, d) = clamp(calendar.get(Calendar.YEAR), calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH), min, max)
        calendar.set(y, m, d)
    }
}

/** This value moved to the nearer end of [rows] (ascending, never empty) when it is outside them. */
private fun Int.nearestIn(rows: List<Int>): Int = coerceIn(rows.first(), rows.last())

/**
 * Calendar date picker component
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateCalendarPicker(
    selectedDate: Calendar,
    onDateSelected: (year: Int, month: Int, day: Int) -> Unit,
    minDate: Calendar? = null,
    maxDate: Calendar? = null,
    dateFormat: String,
    modifier: Modifier = Modifier,
    sheetTextColor: Color = Configuration.DatePicker.defaultSheetTextColor,
    title: String? = null,
    doneButtonText: String? = null,
    sheetBackgroundColor: Color = Configuration.DatePicker.defaultSheetBackgroundColor
) {
    // Only the days in minDate..maxDate can be chosen; a value outside opens on the nearer end.
    val opening = (selectedDate.clone() as Calendar).also { PickerDayRange.clampInto(it, minDate, maxDate) }
    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = PickerDayMillis.of(opening),
        yearRange = (minDate?.get(Calendar.YEAR) ?: 1900)..(maxDate?.get(Calendar.YEAR) ?: 2100),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean =
                PickerDayRange.selectable(utcTimeMillis, minDate, maxDate)

            override fun isSelectableYear(year: Int): Boolean = PickerDayRange.yearSelectable(year, minDate, maxDate)
        }
    )
    
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Title
        Text(
            text = title ?: sheetString(R.string.kjui_sheet_select_date),
            style = MaterialTheme.typography.titleMedium,
            color = sheetTextColor,
            modifier = Modifier.padding(vertical = 8.dp)
        )
        
        DatePicker(
            state = datePickerState,
            // kjui_x7q_calendar: the calendar a UI test reaches into (the month/year header that switches to the
            // year list has no tag of its own; it is material3's).
            modifier = Modifier
                .fillMaxWidth()
                .testTag("kjui_x7q_calendar"),
            showModeToggle = false,
            colors = DatePickerDefaults.colors(
                // The sheet's own colour, never transparent: the year list is drawn OVER the day grid and hides it
                // with this colour (material3 YearPicker: background(colors.containerColor)), so a transparent one
                // let the days show through the years.
                containerColor = sheetBackgroundColor,
                titleContentColor = sheetTextColor,
                headlineContentColor = sheetTextColor,
                weekdayContentColor = sheetTextColor,
                subheadContentColor = sheetTextColor,
                yearContentColor = sheetTextColor,
                currentYearContentColor = sheetTextColor,
                selectedYearContentColor = Configuration.DatePicker.defaultSheetBackgroundColor,
                selectedYearContainerColor = sheetTextColor,
                dayContentColor = sheetTextColor,
                selectedDayContentColor = Configuration.DatePicker.defaultSheetBackgroundColor,
                selectedDayContainerColor = sheetTextColor,
                todayContentColor = sheetTextColor,
                todayDateBorderColor = sheetTextColor
            )
        )
        
        // Confirm button
        Button(
            onClick = {
                datePickerState.selectedDateMillis?.let { millis ->
                    val (y, m, d) = PickerDayMillis.day(millis)
                    val (year, month, day) = PickerDayRange.clamp(y, m, d, minDate, maxDate)
                    onDateSelected(year, month, day)
                }
            },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp)
                .testTag("kjui_x7q_done"),
            colors = ButtonDefaults.buttonColors(
                containerColor = Configuration.DatePicker.SheetButton.defaultButtonBackgroundColor,
                contentColor = Configuration.DatePicker.SheetButton.defaultButtonTextColor
            )
        ) {
            Text(
                text = doneButtonText ?: sheetString(R.string.kjui_sheet_select),
                fontSize = jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp),
                letterSpacing = jsonUILetterSpacing(),
                lineHeight = jsonUILineHeight(jsonUIFontSize(Configuration.DatePicker.SheetButton.defaultFontSize.sp)),
                fontWeight = FontWeight(Configuration.DatePicker.SheetButton.defaultFontWeight),
                color = Configuration.DatePicker.SheetButton.defaultButtonTextColor
            )
        }
    }
}
