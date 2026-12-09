package com.example.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBlueContainer
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGreenContainer
import com.example.ui.theme.SoftGreenText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftOrange
import com.example.ui.theme.SoftOrangeContainer
import com.example.ui.theme.SoftOrangeText
import com.example.util.MemberPerformanceSnapshot
import com.example.util.TaskProgressMetrics
import com.example.util.TaskStatusBarSummary
import kotlin.math.ceil

private data class StageBarPalette(
    val barColor: Color,
    val containerColor: Color,
    val textColor: Color
)

private fun paletteForStage(stageKey: String): StageBarPalette = when (stageKey) {
    "ASSIGNED" -> StageBarPalette(
        barColor = SoftOrange,
        containerColor = SoftOrangeContainer,
        textColor = SoftOrangeText
    )
    "IN_PROGRESS" -> StageBarPalette(
        barColor = AccentPurple,
        containerColor = SoftLavender,
        textColor = SoftLavenderText
    )
    "SUBMITTED" -> StageBarPalette(
        barColor = AccentBlue,
        containerColor = SoftBlueContainer,
        textColor = AccentBlue
    )
    else -> StageBarPalette(
        barColor = Color(0xFF16A34A),
        containerColor = SoftGreenContainer,
        textColor = SoftGreenText
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TaskStatusBarChartCard(
    summary: TaskStatusBarSummary,
    title: String = "Task Progress Overview",
    modifier: Modifier = Modifier
) {
    var selectedStageKey by remember(summary) {
        mutableStateOf(
            summary.bars.firstOrNull { it.count > 0 }?.stageKey
                ?: summary.bars.firstOrNull()?.stageKey
        )
    }
    val selectedBar = remember(summary, selectedStageKey) {
        summary.bars.firstOrNull { it.stageKey == selectedStageKey }
            ?: summary.bars.firstOrNull { it.count > 0 }
            ?: summary.bars.firstOrNull()
    }

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_bar_chart_card")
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
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    Text(
                        text = if (summary.totalActiveTasks == 0) {
                            "No active tasks in scope"
                        } else {
                            "${summary.totalActiveTasks} active tasks across 4 workflow stages"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
                PillBadge(
                    text = "${summary.overallCompletionPercent}% Approved",
                    containerColor = LimeGreen,
                    contentColor = LimeGreenText
                )
            }

            if (summary.totalActiveTasks == 0) {
                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "No active tasks to plot yet",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = "Assign or start tasks to view live counts across Assigned, In Progress, Submitted, and Approved.",
                            style = MaterialTheme.typography.bodySmall,
                            color = SecondaryText,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            } else {
                val yMax = remember(summary.maxCount) {
                    val raw = summary.maxCount.coerceAtLeast(1)
                    if (raw <= 4) 4 else (ceil(raw / 4.0) * 4).toInt()
                }
                val yTicks = remember(yMax) {
                    listOf(yMax, (yMax * 3) / 4, yMax / 2, yMax / 4, 0)
                }

                Surface(
                    color = SoftBackground,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, SoftBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            // Y-Axis Scale Labels
                            Column(
                                modifier = Modifier
                                    .height(172.dp)
                                    .padding(end = 8.dp, top = 22.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.End
                            ) {
                                yTicks.forEach { tick ->
                                    Text(
                                        text = "$tick",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SecondaryText
                                    )
                                }
                            }

                            // Vertical Bar Plot Area
                            val barPlotHeight = 148.dp
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("task_bar_chart_canvas")
                                    .padding(top = 24.dp)
                                    .height(barPlotHeight)
                                    .drawBehind {
                                        val dashEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)
                                        for (step in 0..4) {
                                            val y = size.height * (1f - step / 4f)
                                            drawLine(
                                                color = SoftBorder,
                                                start = Offset(0f, y),
                                                end = Offset(size.width, y),
                                                strokeWidth = 1.dp.toPx(),
                                                pathEffect = if (step == 0) null else dashEffect
                                            )
                                        }
                                    },
                                horizontalArrangement = Arrangement.SpaceEvenly,
                                verticalAlignment = Alignment.Bottom
                            ) {
                                summary.bars.forEach { bar ->
                                    val palette = paletteForStage(bar.stageKey)
                                    val isSelected = selectedBar?.stageKey == bar.stageKey
                                    val targetRatio = if (yMax > 0) {
                                        (bar.count.toFloat() / yMax.toFloat()).coerceIn(0f, 1f)
                                    } else 0f
                                    val animatedRatio by animateFloatAsState(
                                        targetValue = targetRatio,
                                        animationSpec = tween(durationMillis = 480),
                                        label = "bar_height_${bar.stageKey}"
                                    )
                                    val barHeight = if (bar.count == 0) {
                                        3.dp
                                    } else {
                                        (barPlotHeight * animatedRatio).coerceAtLeast(10.dp)
                                    }

                                    Column(
                                        modifier = Modifier
                                            .weight(1f)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(
                                                if (isSelected) PureWhite.copy(alpha = 0.72f) else Color.Transparent
                                            )
                                            .clickable { selectedStageKey = bar.stageKey }
                                            .padding(horizontal = 6.dp)
                                            .testTag("bar_stage_${bar.stageKey.lowercase()}"),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Bottom
                                    ) {
                                        Text(
                                            text = "${bar.count}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = if (bar.count > 0) PrimaryBlack else SecondaryText,
                                            modifier = Modifier
                                                .padding(bottom = 4.dp)
                                                .testTag("bar_count_${bar.stageKey.lowercase()}")
                                        )
                                        Box(
                                            modifier = Modifier
                                                .width(34.dp)
                                                .height(barHeight)
                                                .clip(RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                                                .background(
                                                    if (bar.count > 0) palette.barColor
                                                    else SecondaryText.copy(alpha = 0.35f)
                                                )
                                        )
                                    }
                                }
                            }
                        }

                        // X-Axis Category Labels
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 26.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            summary.bars.forEach { bar ->
                                val isSelected = selectedBar?.stageKey == bar.stageKey
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable { selectedStageKey = bar.stageKey }
                                        .padding(vertical = 4.dp, horizontal = 2.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = bar.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) PrimaryBlack else SecondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }

                // Interactive Selected Stage Detail Strip
                selectedBar?.let { bar ->
                    val palette = paletteForStage(bar.stageKey)
                    Surface(
                        color = if (bar.count == 0) SoftBackground else palette.containerColor.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, SoftBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("bar_detail_panel")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${bar.label} (${bar.count} ${if (bar.count == 1) "task" else "tasks"})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    text = "${bar.percentOfActive}% of active",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (bar.count == 0) SecondaryText else palette.textColor
                                )
                            }
                            Text(
                                text = if (bar.count == 0) {
                                    "No active tasks currently in ${bar.label}."
                                } else {
                                    "Logged Hours: ${bar.loggedHours}h • Estimated Hours: ${bar.estimatedHours}h"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack
                            )
                        }
                    }
                }

                // Legend
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    summary.bars.forEach { bar ->
                        val palette = paletteForStage(bar.stageKey)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(palette.barColor)
                            )
                            Text(
                                "${bar.label} (${bar.count})",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun TaskProgressOverviewCard(
    metrics: TaskProgressMetrics,
    title: String = "Task Completion & Progress",
    modifier: Modifier = Modifier
) {
    val overallFraction by animateFloatAsState(
        targetValue = (metrics.completionPercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 550),
        label = "overall_completion_progress"
    )

    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("task_progress_overview_card")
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
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = PrimaryBlack
                    )
                    Text(
                        text = if (metrics.totalTasks == 0) {
                            "No active tasks in scope"
                        } else {
                            "${metrics.completedCount} of ${metrics.totalTasks} tasks completed"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = SecondaryText
                    )
                }
                PillBadge(
                    text = "${metrics.completionPercent}%",
                    containerColor = LimeGreen,
                    contentColor = LimeGreenText
                )
            }

            Surface(
                color = SoftBackground,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SoftBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Overall Completion",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = PrimaryBlack
                        )
                        Text(
                            text = "${metrics.completedCount}/${metrics.totalTasks} (${metrics.completionPercent}%)",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = LimeGreenText
                        )
                    }
                    LinearProgressIndicator(
                        progress = { overallFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(999.dp))
                            .testTag("overall_completion_progress_bar"),
                        color = LimeGreenText,
                        trackColor = PureWhite
                    )
                }
            }

            val total = metrics.totalTasks.coerceAtLeast(1)
            ProgressMetricRow(
                label = "Approved / Completed",
                count = metrics.approvedCount,
                total = metrics.totalTasks,
                fraction = metrics.approvedCount.toFloat() / total.toFloat(),
                barColor = LimeGreenText,
                trackColor = SoftBackground
            )
            ProgressMetricRow(
                label = "Submitted (Awaiting Review)",
                count = metrics.submittedCount,
                total = metrics.totalTasks,
                fraction = metrics.submittedCount.toFloat() / total.toFloat(),
                barColor = AccentBlue,
                trackColor = SoftBlueContainer
            )
            ProgressMetricRow(
                label = "In Progress",
                count = metrics.inProgressCount,
                total = metrics.totalTasks,
                fraction = metrics.inProgressCount.toFloat() / total.toFloat(),
                barColor = AccentPurple,
                trackColor = SoftLavender
            )
            ProgressMetricRow(
                label = "Pending / Assigned",
                count = metrics.pendingCount,
                total = metrics.totalTasks,
                fraction = metrics.pendingCount.toFloat() / total.toFloat(),
                barColor = SoftOrange,
                trackColor = SoftOrangeContainer
            )
        }
    }
}

@Composable
private fun ProgressMetricRow(
    label: String,
    count: Int,
    total: Int,
    fraction: Float,
    barColor: Color,
    trackColor: Color
) {
    val pct = if (total > 0) ((count * 100.0) / total).toInt().coerceIn(0, 100) else 0
    val animatedFraction by animateFloatAsState(
        targetValue = if (total > 0) fraction.coerceIn(0f, 1f) else 0f,
        animationSpec = tween(durationMillis = 500),
        label = "progress_$label"
    )
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = PrimaryBlack
            )
            Text(
                text = "$count ($pct%)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = SecondaryText
            )
        }
        LinearProgressIndicator(
            progress = { animatedFraction },
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(999.dp)),
            color = barColor,
            trackColor = trackColor
        )
    }
}

@Composable
fun MemberDeliveryProgressCard(
    stats: List<MemberPerformanceSnapshot>,
    modifier: Modifier = Modifier
) {
    Card(
        shape = TeamFlowCardShape,
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        border = BorderStroke(1.dp, SoftBorder),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("member_delivery_progress_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Member Delivery Progress",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = PrimaryBlack
            )

            if (stats.isEmpty()) {
                Text(
                    text = "Invite team members and assign tasks to track live delivery progress.",
                    style = MaterialTheme.typography.bodySmall,
                    color = SecondaryText
                )
            } else {
                stats.forEach { member ->
                    val targetRatio = if (member.assignedCount > 0) {
                        (member.approvedCount.toFloat() / member.assignedCount.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    val animatedRatio by animateFloatAsState(
                        targetValue = targetRatio,
                        animationSpec = tween(durationMillis = 500),
                        label = "member_progress_${member.memberUid}"
                    )
                    val pct = (targetRatio * 100f).toInt()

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
                                    color = PrimaryBlack,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${member.approvedCount}/${member.assignedCount} ($pct%) • ${"%.1f".format(member.totalHoursLogged)}h",
                                style = MaterialTheme.typography.labelSmall,
                                color = SecondaryText
                            )
                        }
                        LinearProgressIndicator(
                            progress = { animatedRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(999.dp)),
                            color = AccentPurple,
                            trackColor = SoftBackground
                        )
                    }
                }
            }
        }
    }
}
