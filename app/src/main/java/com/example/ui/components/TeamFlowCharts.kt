package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderContainer
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftLimeContainer
import com.example.ui.theme.SoftOrange
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.ui.theme.SoftPinkText
import com.example.ui.theme.SoftRedText
import com.example.util.MemberPerformanceSnapshot
import com.example.util.Productivity30DaySummary
import com.example.util.TeamAnalyticsSnapshot
import com.example.util.WeeklyDayBreakdown

@Composable
fun WeeklyProductivityChart(
    breakdowns: List<WeeklyDayBreakdown>,
    modifier: Modifier = Modifier
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Weekly Productivity",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    Text(
                        text = "Mon–Sun task flow",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    LegendDot("Assigned", AccentBlue)
                    LegendDot("Submitted", AccentPurple)
                    LegendDot("Approved", LimeGreen)
                }
            }

            val maxVal = breakdowns.maxOfOrNull {
                maxOf(it.assignedCount, it.submittedCount, it.approvedCount)
            }?.coerceAtLeast(1) ?: 1

            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(152.dp)
                    .padding(top = 6.dp)
            ) {
                val count = breakdowns.size.coerceAtLeast(1)
                val slotWidth = size.width / count
                val barWidth = (slotWidth * 0.22f).coerceIn(7f, 18f)
                val gap = barWidth * 0.35f
                val chartHeight = size.height - 10f

                // Subtle horizontal guide lines
                listOf(0f, 0.5f, 1f).forEach { pct ->
                    val y = chartHeight * pct
                    drawLine(
                        color = SoftBorder,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (pct == 1f) 2.5f else 1.2f
                    )
                }

                breakdowns.forEachIndexed { idx, day ->
                    val centerX = slotWidth * idx + slotWidth / 2f
                    val totalGroupWidth = barWidth * 3 + gap * 2
                    val startX = centerX - totalGroupWidth / 2f

                    val values = listOf(
                        day.assignedCount to AccentBlue,
                        day.submittedCount to AccentPurple,
                        day.approvedCount to LimeGreen
                    )
                    values.forEachIndexed { bIdx, (v, color) ->
                        val ratio = v.toFloat() / maxVal.toFloat()
                        val h = (chartHeight * ratio).coerceAtLeast(if (v > 0) 8f else 3f)
                        val x = startX + bIdx * (barWidth + gap)
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(x, chartHeight - h),
                            size = Size(barWidth, h),
                            cornerRadius = CornerRadius(8f, 8f)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                breakdowns.forEach { day ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = day.dayLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                        Text(
                            text = "${day.approvedCount}/${day.assignedCount}",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryBlack
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ThirtyDayProductivityBarChart(
    summary: Productivity30DaySummary,
    modifier: Modifier = Modifier
) {
    val days = summary.days
    val defaultIndex = remember(days) {
        val lastActive = days.indexOfLast { it.completedCount > 0 || it.pendingCount > 0 }
        if (lastActive >= 0) lastActive else (days.size - 1).coerceAtLeast(0)
    }
    var selectedIndex by remember(days) { mutableIntStateOf(defaultIndex) }
    val safeSelectedIndex = selectedIndex.coerceIn(0, (days.size - 1).coerceAtLeast(0))
    val selectedDay = days.getOrNull(safeSelectedIndex)
    val totalWindowTasks = summary.totalCompleted + summary.totalPending
    val completionPct = if (totalWindowTasks > 0) {
        (summary.totalCompleted * 100) / totalWindowTasks
    } else 0

    val scrollState = rememberScrollState()
    LaunchedEffect(days.size) {
        scrollState.scrollTo(scrollState.maxValue)
    }

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("thirty_day_productivity_chart")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Completed vs Pending",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    Text(
                        text = "${summary.windowStartLabel} – ${summary.windowEndLabel} (30 days)",
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LegendDot("Completed", LimeGreen)
                    LegendDot("Pending", SoftOrange)
                }
            }

            // 30-day totals KPI chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ProductivityStatPill(
                    label = "Completed",
                    value = summary.totalCompleted.toString(),
                    containerColor = SoftLimeContainer,
                    contentColor = LimeGreenText,
                    modifier = Modifier.weight(1f)
                )
                ProductivityStatPill(
                    label = "Pending",
                    value = summary.totalPending.toString(),
                    containerColor = SoftOrangeContainer,
                    contentColor = SoftOrangeText,
                    modifier = Modifier.weight(1f)
                )
                ProductivityStatPill(
                    label = "Completion",
                    value = "$completionPct%",
                    containerColor = SoftLavenderContainer,
                    contentColor = SoftLavenderText,
                    modifier = Modifier.weight(1f)
                )
            }

            // Selected day callout
            if (selectedDay != null) {
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = selectedDay.shortDateLabel,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = "${selectedDay.completedCount} completed • ${selectedDay.pendingCount} pending",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = PrimaryBlack
                        )
                    }
                }
            }

            val maxVal = days.maxOfOrNull { maxOf(it.completedCount, it.pendingCount) }
                ?.coerceAtLeast(1) ?: 1
            val midLabel = ((maxVal + 1) / 2).toString()
            val slotWidthDp = 38.dp
            val chartHeightDp = 156.dp
            val density = LocalDensity.current
            val slotWidthPx = with(density) { slotWidthDp.toPx() }
            val totalWidthDp = slotWidthDp * days.size.coerceAtLeast(1)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                // Fixed Y-Axis labels
                Column(
                    modifier = Modifier
                        .width(28.dp)
                        .height(chartHeightDp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End
                ) {
                    Text(
                        text = maxVal.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = SecondaryText,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text(
                        text = midLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = SecondaryText,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.labelSmall,
                        fontSize = 10.sp,
                        color = SecondaryText,
                        modifier = Modifier.padding(end = 6.dp)
                    )
                }

                // Horizontally scrollable 30-day bar canvas + X-axis date ticks
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState)
                ) {
                    Column(modifier = Modifier.width(totalWidthDp)) {
                        Canvas(
                            modifier = Modifier
                                .width(totalWidthDp)
                                .height(chartHeightDp)
                                .pointerInput(days) {
                                    detectTapGestures { offset ->
                                        if (days.isNotEmpty() && slotWidthPx > 0f) {
                                            val tapped = (offset.x / slotWidthPx)
                                                .toInt()
                                                .coerceIn(0, days.lastIndex)
                                            selectedIndex = tapped
                                        }
                                    }
                                }
                        ) {
                            val chartBottom = size.height - 6f
                            val usableHeight = (chartBottom - 6f).coerceAtLeast(24f)

                            listOf(0f, 0.5f, 1f).forEach { pct ->
                                val y = 6f + usableHeight * pct
                                drawLine(
                                    color = SoftBorder,
                                    start = Offset(0f, y),
                                    end = Offset(size.width, y),
                                    strokeWidth = if (pct == 1f) 2.2f else 1.2f
                                )
                            }

                            days.forEachIndexed { idx, day ->
                                val slotStartX = idx * slotWidthPx
                                if (idx == safeSelectedIndex) {
                                    drawRoundRect(
                                        color = SoftLavender.copy(alpha = 0.38f),
                                        topLeft = Offset(slotStartX + 3f, 2f),
                                        size = Size((slotWidthPx - 6f).coerceAtLeast(8f), chartBottom),
                                        cornerRadius = CornerRadius(10f, 10f)
                                    )
                                }

                                val barWidth = (slotWidthPx * 0.28f).coerceIn(7f, 13f)
                                val gap = (barWidth * 0.30f).coerceAtLeast(3f)
                                val pairWidth = barWidth * 2 + gap
                                val pairStartX = slotStartX + (slotWidthPx - pairWidth) / 2f

                                val completedH = if (day.completedCount > 0) {
                                    (usableHeight * (day.completedCount.toFloat() / maxVal.toFloat()))
                                        .coerceAtLeast(8f)
                                } else 3f
                                val pendingH = if (day.pendingCount > 0) {
                                    (usableHeight * (day.pendingCount.toFloat() / maxVal.toFloat()))
                                        .coerceAtLeast(8f)
                                } else 3f

                                drawRoundRect(
                                    color = if (day.completedCount > 0) LimeGreen else SoftBorder,
                                    topLeft = Offset(pairStartX, chartBottom - completedH),
                                    size = Size(barWidth, completedH),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                                drawRoundRect(
                                    color = if (day.pendingCount > 0) SoftOrange else SoftBorder,
                                    topLeft = Offset(pairStartX + barWidth + gap, chartBottom - pendingH),
                                    size = Size(barWidth, pendingH),
                                    cornerRadius = CornerRadius(6f, 6f)
                                )
                            }
                        }

                        Row(modifier = Modifier.width(totalWidthDp)) {
                            days.forEachIndexed { idx, day ->
                                val isSelected = idx == safeSelectedIndex
                                val parts = day.shortDateLabel.split(" ")
                                val dayNum = parts.getOrNull(0) ?: day.shortDateLabel
                                val monthAbbr = parts.getOrNull(1).orEmpty()
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.width(slotWidthDp)
                                ) {
                                    Text(
                                        text = dayNum,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontSize = 10.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) PrimaryBlack else SecondaryText,
                                        textAlign = TextAlign.Center
                                    )
                                    if (idx == 0 || idx == days.lastIndex || dayNum == "01" || isSelected) {
                                        Text(
                                            text = monthAbbr,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontSize = 9.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) PrimaryBlack else SecondaryText,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductivityStatPill(
    label: String,
    value: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor.copy(alpha = 0.85f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = contentColor
            )
        }
    }
}

@Composable
fun TaskStatusDistributionChart(
    analytics: TeamAnalyticsSnapshot,
    modifier: Modifier = Modifier
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Task Status Distribution",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )

            val segments = listOf(
                Triple("Assigned", analytics.assignedCount, AccentBlue),
                Triple("In Progress", analytics.inProgressCount, AccentPurple),
                Triple("Submitted", analytics.submittedCount, SoftOrange),
                Triple("Approved", analytics.approvedCount, LimeGreen),
                Triple("Rejected", analytics.rejectedCount, SoftRedText),
                Triple("Blocked", analytics.blockedCount, SoftPinkText)
            )
            val total = segments.sumOf { it.second }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                Box(
                    modifier = Modifier.size(116.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.size(106.dp)) {
                        val stroke = Stroke(width = 22f, cap = StrokeCap.Butt)
                        if (total == 0) {
                            drawArc(
                                color = SoftBorder,
                                startAngle = 0f,
                                sweepAngle = 360f,
                                useCenter = false,
                                style = stroke
                            )
                        } else {
                            var startAngle = -90f
                            segments.filter { it.second > 0 }.forEach { (_, count, color) ->
                                val sweep = (count.toFloat() / total.toFloat()) * 360f
                                drawArc(
                                    color = color,
                                    startAngle = startAngle,
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = stroke
                                )
                                startAngle += sweep
                            }
                        }
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "${analytics.completionRatePercent}%",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = "Approved",
                            style = MaterialTheme.typography.labelSmall,
                            color = SecondaryText
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    segments.forEach { (label, count, color) ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            LegendDot(label, color)
                            Text(
                                text = count.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun MemberPerformanceChart(
    stats: List<MemberPerformanceSnapshot>,
    modifier: Modifier = Modifier
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Member Performance",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )

            if (stats.isEmpty()) {
                Text(
                    text = "Invite team members and assign tasks to track live delivery metrics.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            } else {
                stats.forEach { member ->
                    val ratio = if (member.assignedCount > 0) {
                        (member.approvedCount.toFloat() / member.assignedCount.toFloat()).coerceIn(0f, 1f)
                    } else 0f

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                MemberAvatarBadge(name = member.displayName, size = 26.dp)
                                Text(
                                    text = member.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryBlack
                                )
                            }
                            Text(
                                text = "${member.approvedCount}/${member.assignedCount} • ${member.onTimeRatePercent}% on-time",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(8.dp)),
                            color = AccentPurple,
                            trackColor = SoftBackground
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = SecondaryText
        )
    }
}
