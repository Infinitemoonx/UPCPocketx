package com.upcpocket.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.upcpocket.app.designsystem.UiStyle
import com.upcpocket.app.ui.theme.LocalUiStyle
import com.upcpocket.app.ui.theme.UPC_DARK_FILLED_BUTTON_BLUE
import com.upcpocket.app.ui.theme.isDarkTheme
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

private const val WHEEL_LOOP_COUNT = 2000
private val WHEEL_ITEM_HEIGHT = 48.dp
private val SHEET_TOP_SHAPE = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)

private val HOUR_LABELS = List(24) { "%02d".format(Locale.CHINA, it) }
private val MINUTE_LABELS = List(60) { "%02d".format(Locale.CHINA, it) }
private val MONTH_LABELS = List(12) { "${it + 1}月" }

/** 日期时间滚轮底部面板当前的编辑页签。 */
enum class WheelDateTimePickerTab {
    DATE,
    TIME,
}

/**
 * 底部弹出的日期时间滚轮选择面板，适配 Material 3、轻量玻璃与石油大学风格。
 *
 * 默认高亮时间胶囊并显示 24 小时制时/分双列滚轮；点击日期或时间胶囊可在年/月/日三列滚轮与
 * 时/分双列滚轮间切换，确认时返回选中的完整本地日期与时间。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CampusDateTimeWheelSheet(
    visible: Boolean,
    title: String,
    rowLabel: String,
    initialDate: LocalDate,
    initialTime: LocalTime,
    onDismissRequest: () -> Unit,
    onConfirm: (LocalDate, LocalTime) -> Unit,
    modifier: Modifier = Modifier,
    confirmTestTag: String? = null,
    cancelTestTag: String? = null,
    yearRange: IntRange = 2000..2100,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var activeTab by remember(visible) { mutableStateOf(WheelDateTimePickerTab.TIME) }
    var selectedDate by remember(visible, initialDate) { mutableStateOf(initialDate) }
    var selectedHour by remember(visible, initialTime) { mutableIntStateOf(initialTime.hour) }
    var selectedMinute by remember(visible, initialTime) { mutableIntStateOf(initialTime.minute) }

    val effectiveYearRange = remember(yearRange, initialDate.year) {
        minOf(yearRange.first, initialDate.year)..maxOf(yearRange.last, initialDate.year)
    }

    val isGlass = LocalUiStyle.current == UiStyle.LIQUID_GLASS
    val dark = isDarkTheme()
    val dividerColor = if (isGlass) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (dark) 0.14f else 0.12f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    }

    GlassModalBottomSheet(
        visible = visible,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        sheetState = sheetState,
        skipPartiallyExpanded = true,
        shape = SHEET_TOP_SHAPE,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        dragHandle = null,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 22.dp, bottom = 16.dp),
        ) {
            Text(
                text = title,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                ),
                color = MaterialTheme.colorScheme.onSurface,
            )

            Spacer(Modifier.height(18.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = rowLabel,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    WheelPickerCapsule(
                        text = "${selectedDate.year}年${selectedDate.monthValue}月${selectedDate.dayOfMonth}日",
                        selected = activeTab == WheelDateTimePickerTab.DATE,
                        onClick = { activeTab = WheelDateTimePickerTab.DATE },
                        modifier = Modifier.testTag("wheel_picker_date_capsule"),
                    )
                    WheelPickerCapsule(
                        text = "%02d:%02d".format(Locale.CHINA, selectedHour, selectedMinute),
                        selected = activeTab == WheelDateTimePickerTab.TIME,
                        onClick = { activeTab = WheelDateTimePickerTab.TIME },
                        modifier = Modifier.testTag("wheel_picker_time_capsule"),
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            HorizontalDivider(
                modifier = Modifier.padding(horizontal = 20.dp),
                thickness = 0.75.dp,
                color = dividerColor,
            )

            Spacer(Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .height(WHEEL_ITEM_HEIGHT * 3),
            ) {
                CampusReducedCrossfade(
                    targetState = activeTab,
                    modifier = Modifier.fillMaxSize(),
                ) { tab ->
                    when (tab) {
                        WheelDateTimePickerTab.TIME -> {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 28.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                CampusWheelPicker(
                                    items = HOUR_LABELS,
                                    selectedIndex = selectedHour,
                                    onSelectedIndexChange = { selectedHour = it },
                                    circular = true,
                                    itemHeight = WHEEL_ITEM_HEIGHT,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wheel_picker_hour"),
                                )
                                CampusWheelPicker(
                                    items = MINUTE_LABELS,
                                    selectedIndex = selectedMinute,
                                    onSelectedIndexChange = { selectedMinute = it },
                                    circular = true,
                                    itemHeight = WHEEL_ITEM_HEIGHT,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wheel_picker_minute"),
                                )
                            }
                        }

                        WheelDateTimePickerTab.DATE -> {
                            val years = remember(effectiveYearRange) {
                                effectiveYearRange.toList()
                            }
                            val yearLabels = remember(years) {
                                years.map { "${it}年" }
                            }
                            val daysInMonth = YearMonth.of(
                                selectedDate.year,
                                selectedDate.monthValue,
                            ).lengthOfMonth()
                            val dayLabels = remember(daysInMonth) {
                                List(daysInMonth) { "${it + 1}日" }
                            }
                            val yearIndex = (selectedDate.year - effectiveYearRange.first)
                                .coerceIn(0, years.lastIndex)
                            val monthIndex = (selectedDate.monthValue - 1).coerceIn(0, 11)
                            val dayIndex = (selectedDate.dayOfMonth - 1).coerceIn(0, daysInMonth - 1)

                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                CampusWheelPicker(
                                    items = yearLabels,
                                    selectedIndex = yearIndex,
                                    onSelectedIndexChange = { idx ->
                                        val newYear = years[idx]
                                        val maxDay = YearMonth.of(
                                            newYear,
                                            selectedDate.monthValue,
                                        ).lengthOfMonth()
                                        selectedDate = LocalDate.of(
                                            newYear,
                                            selectedDate.monthValue,
                                            selectedDate.dayOfMonth.coerceAtMost(maxDay),
                                        )
                                    },
                                    circular = false,
                                    itemHeight = WHEEL_ITEM_HEIGHT,
                                    modifier = Modifier
                                        .weight(1.25f)
                                        .testTag("wheel_picker_year"),
                                )
                                CampusWheelPicker(
                                    items = MONTH_LABELS,
                                    selectedIndex = monthIndex,
                                    onSelectedIndexChange = { idx ->
                                        val newMonth = idx + 1
                                        val maxDay = YearMonth.of(
                                            selectedDate.year,
                                            newMonth,
                                        ).lengthOfMonth()
                                        selectedDate = LocalDate.of(
                                            selectedDate.year,
                                            newMonth,
                                            selectedDate.dayOfMonth.coerceAtMost(maxDay),
                                        )
                                    },
                                    circular = true,
                                    itemHeight = WHEEL_ITEM_HEIGHT,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wheel_picker_month"),
                                )
                                CampusWheelPicker(
                                    items = dayLabels,
                                    selectedIndex = dayIndex,
                                    onSelectedIndexChange = { idx ->
                                        val maxDay = YearMonth.of(
                                            selectedDate.year,
                                            selectedDate.monthValue,
                                        ).lengthOfMonth()
                                        selectedDate = LocalDate.of(
                                            selectedDate.year,
                                            selectedDate.monthValue,
                                            (idx + 1).coerceIn(1, maxDay),
                                        )
                                    },
                                    circular = true,
                                    itemHeight = WHEEL_ITEM_HEIGHT,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("wheel_picker_day"),
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WHEEL_ITEM_HEIGHT)
                        .align(Alignment.Center),
                ) {
                    HorizontalDivider(
                        modifier = Modifier.align(Alignment.TopCenter),
                        thickness = 0.75.dp,
                        color = dividerColor,
                    )
                    HorizontalDivider(
                        modifier = Modifier.align(Alignment.BottomCenter),
                        thickness = 0.75.dp,
                        color = dividerColor,
                    )
                }
            }

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val cancelModifier = Modifier
                    .weight(1f)
                    .let { if (cancelTestTag != null) it.testTag(cancelTestTag) else it }
                val confirmModifier = Modifier
                    .weight(1f)
                    .let { if (confirmTestTag != null) it.testTag(confirmTestTag) else it }

                SheetActionTextButton(
                    text = "取消",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontWeight = FontWeight.Medium,
                    onClick = onDismissRequest,
                    modifier = cancelModifier,
                )
                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(18.dp)
                        .background(dividerColor),
                )
                SheetActionTextButton(
                    text = "确定",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    onClick = {
                        onConfirm(
                            selectedDate,
                            LocalTime.of(selectedHour, selectedMinute),
                        )
                    },
                    modifier = confirmModifier,
                )
            }
        }
    }
}

/**
 * 基于 `LazyColumn` 与 `rememberSnapFlingBehavior` 的三行垂直吸附滚轮。
 */
@Composable
fun CampusWheelPicker(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    circular: Boolean = true,
    itemHeight: Dp = WHEEL_ITEM_HEIGHT,
) {
    val count = items.size
    if (count == 0) return

    val safeSelectedIndex = selectedIndex.coerceIn(0, count - 1)
    key(count, circular) {
        val initialVirtualIndex = remember {
            wheelVirtualIndexFor(safeSelectedIndex, count, circular)
        }
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = initialVirtualIndex)
        val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
        val scope = rememberCoroutineScope()
        val reducedMotion = rememberCampusReducedMotion()

        val totalCount = if (circular) count * WHEEL_LOOP_COUNT else count
        val centeredVirtualIndex by remember(listState) {
            derivedStateOf { findCenteredWheelIndex(listState.layoutInfo) }
        }

        val latestOnSelect by rememberUpdatedState(onSelectedIndexChange)
        LaunchedEffect(listState, count, circular) {
            snapshotFlow {
                val idx = findCenteredWheelIndex(listState.layoutInfo) ?: return@snapshotFlow null
                if (circular) idx % count else idx.coerceIn(0, count - 1)
            }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { realIndex ->
                    latestOnSelect(realIndex)
                }
        }

        LaunchedEffect(safeSelectedIndex, count, circular) {
            if (listState.isScrollInProgress) return@LaunchedEffect
            val currentReal = findCenteredWheelIndex(listState.layoutInfo)?.let {
                if (circular) it % count else it.coerceIn(0, count - 1)
            }
            if (currentReal != null && currentReal != safeSelectedIndex) {
                listState.scrollToItem(wheelVirtualIndexFor(safeSelectedIndex, count, circular))
            }
        }

        val itemTextStyle = MaterialTheme.typography.titleLarge.copy(
            fontSize = 21.sp,
            lineHeight = 26.sp,
            fontFeatureSettings = "tnum",
        )
        val textColor = MaterialTheme.colorScheme.onSurface

        LazyColumn(
            state = listState,
            flingBehavior = flingBehavior,
            contentPadding = PaddingValues(vertical = itemHeight),
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = modifier.height(itemHeight * 3),
        ) {
            items(
                count = totalCount,
                key = { index -> index },
                contentType = { "wheel_item" },
            ) { virtualIndex ->
                val realIndex = if (circular) virtualIndex % count else virtualIndex
                val label = items[realIndex]
                val isCentered by remember(virtualIndex) {
                    derivedStateOf { centeredVirtualIndex == virtualIndex }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(itemHeight)
                        .graphicsLayer {
                            val info = findVisibleWheelItem(listState.layoutInfo, virtualIndex)
                            if (info != null) {
                                val layoutInfo = listState.layoutInfo
                                val viewportCenter =
                                    (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2f
                                val itemCenter = info.offset + info.size / 2f
                                val distance = abs(itemCenter - viewportCenter) /
                                    info.size.coerceAtLeast(1)
                                val clamped = distance.coerceIn(0f, 1f)
                                val scale = lerp(1f, 0.78f, clamped)
                                scaleX = scale
                                scaleY = scale
                                alpha = lerp(1f, 0.42f, clamped)
                            }
                        }
                        .clickable(
                            interactionSource = null,
                            indication = null,
                        ) {
                            scope.launch {
                                if (reducedMotion) {
                                    listState.scrollToItem(virtualIndex)
                                } else {
                                    listState.animateScrollToItem(virtualIndex)
                                }
                            }
                        }
                        .semantics {
                            selected = isCentered
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = label,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        style = itemTextStyle.copy(
                            fontWeight = if (isCentered) FontWeight.SemiBold else FontWeight.Normal,
                        ),
                        color = textColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun WheelPickerCapsule(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val style = LocalUiStyle.current
    val dark = isDarkTheme()
    val scheme = MaterialTheme.colorScheme
    val isGlass = style == UiStyle.LIQUID_GLASS
    val isUpc = style == UiStyle.UPC

    val activeContainer = when {
        isGlass -> scheme.primary.copy(alpha = if (dark) 0.34f else 0.22f)
        isUpc && dark -> UPC_DARK_FILLED_BUTTON_BLUE
        else -> scheme.primary
    }
    val activeContent = when {
        isGlass -> ensureContrast(activeContainer, scheme.primary, scheme.onSurface)
        isUpc && dark -> Color.White
        else -> scheme.onPrimary
    }
    val inactiveContainer = when {
        isGlass -> scheme.surfaceContainerHigh.copy(alpha = 0.42f)
        isUpc && !dark -> scheme.surfaceContainer
        else -> scheme.surfaceContainerHigh
    }
    val inactiveContent = scheme.onSurface

    val containerColor by animateColorAsState(
        targetValue = if (selected) activeContainer else inactiveContainer,
        animationSpec = CampusMotion.snappySpring(),
        label = "Wheel capsule container",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) activeContent else inactiveContent,
        animationSpec = CampusMotion.snappySpring(),
        label = "Wheel capsule content",
    )
    val border = when {
        isGlass -> glassBorder()
        isUpc && dark && selected -> BorderStroke(0.75.dp, scheme.primary.copy(alpha = 0.55f))
        isUpc && dark -> BorderStroke(0.5.dp, Color.White.copy(alpha = 0.12f))
        else -> null
    }

    val interactions = remember { MutableInteractionSource() }
    val surfaceModifier = modifier
        .campusPressScale(interactions, pressedScale = 0.96f)
        .let { if (isGlass) it.glassHighlight(CircleShape) else it }
        .semantics {
            this.selected = selected
            role = Role.Tab
        }

    Surface(
        onClick = onClick,
        modifier = surfaceModifier,
        shape = CircleShape,
        color = containerColor,
        contentColor = contentColor,
        border = border,
        interactionSource = interactions,
    ) {
        Text(
            text = text,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        )
    }
}

@Composable
private fun SheetActionTextButton(
    text: String,
    color: Color,
    fontWeight: FontWeight,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactions = remember { MutableInteractionSource() }
    TextButton(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .campusPressScale(interactions, pressedScale = 0.96f),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        interactionSource = interactions,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium.copy(
                fontSize = 16.sp,
                fontWeight = fontWeight,
            ),
            maxLines = 1,
        )
    }
}

private fun wheelVirtualIndexFor(realIndex: Int, count: Int, circular: Boolean): Int {
    val clamped = realIndex.coerceIn(0, (count - 1).coerceAtLeast(0))
    return if (circular) (WHEEL_LOOP_COUNT / 2) * count + clamped else clamped
}

private fun findCenteredWheelIndex(layoutInfo: LazyListLayoutInfo): Int? {
    val visibleItems = layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty()) return null
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    var closestIndex: Int? = null
    var minDistance = Int.MAX_VALUE
    for (i in visibleItems.indices) {
        val info = visibleItems[i]
        val itemCenter = info.offset + info.size / 2
        val distance = abs(itemCenter - viewportCenter)
        if (distance < minDistance) {
            minDistance = distance
            closestIndex = info.index
        }
    }
    return closestIndex
}

private fun findVisibleWheelItem(
    layoutInfo: LazyListLayoutInfo,
    virtualIndex: Int,
) = layoutInfo.visibleItemsInfo.let { items ->
    var found: androidx.compose.foundation.lazy.LazyListItemInfo? = null
    for (i in items.indices) {
        if (items[i].index == virtualIndex) {
            found = items[i]
            break
        }
    }
    found
}

@Composable
private fun ensureContrast(tint: Color, preferred: Color, fallback: Color): Color {
    if (!preferred.isSpecified || !tint.isSpecified || tint.alpha == 0f) return preferred
    val surface = MaterialTheme.colorScheme.surface
    val backdrop = tint.compositeOver(surface)
    val bgLum = backdrop.luminance()
    val fgLum = preferred.compositeOver(backdrop).luminance()
    val ratio = (maxOf(bgLum, fgLum) + 0.05f) / (minOf(bgLum, fgLum) + 0.05f)
    return if (ratio >= 4.5f) preferred else fallback
}
