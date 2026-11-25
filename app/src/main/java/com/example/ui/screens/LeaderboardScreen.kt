package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.BorderSlate
import com.example.ui.theme.DangerRed
import com.example.ui.theme.DarkNavy
import com.example.ui.theme.ForestGreen
import com.example.ui.theme.ForestGreenContainer
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoContainer
import com.example.ui.theme.PremiumGold
import com.example.ui.theme.PremiumGoldContainer
import com.example.ui.theme.PremiumGoldDark
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SuccessContainer
import com.example.ui.theme.SuccessGreen
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime
import com.example.util.LeaderboardPeriod
import com.example.util.PointsCalculator

@Composable
fun LeaderboardScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    val period = LeaderboardPeriod.entries.getOrElse(selectedTab) { LeaderboardPeriod.LIFETIME }

    val entries = remember(period, bundle.pointTransactions, bundle.members) {
        PointsCalculator.computeLeaderboard(
            period = period,
            transactions = bundle.pointTransactions,
            members = bundle.members
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .testTag("leaderboard_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(selectedTabIndex = selectedTab) {
            LeaderboardPeriod.entries.forEachIndexed { idx, p ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    text = { Text(p.label) },
                    modifier = Modifier.testTag("leaderboard_tab_${p.name.lowercase()}")
                )
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            item {
                Card(
                    shape = MaterialTheme.shapes.large,
                    colors = CardDefaults.cardColors(containerColor = ForestGreen),
                    modifier = Modifier
                        .widthIn(max = 760.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(PremiumGold),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = "Leaderboard Trophy",
                                tint = DarkNavy,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${period.label} Leaderboard",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PureWhite
                            )
                            Text(
                                text = period.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = ForestGreenContainer
                            )
                        }
                    }
                }
            }

            if (entries.isEmpty()) {
                item {
                    TeamFlowEmptyState(
                        title = "No Active Member Rankings Yet",
                        subtitle = "Approved task submissions earn time-based points automatically.",
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
            } else {
                items(entries, key = { it.memberUid }) { entry ->
                    val isCurrentUser = entry.memberUid == currentUserId
                    val isTopThree = entry.rank <= 3
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrentUser) ForestGreenContainer.copy(alpha = 0.35f)
                            else MaterialTheme.colorScheme.surface
                        ),
                        border = BorderStroke(
                            width = if (isCurrentUser) 1.5.dp else 1.dp,
                            color = if (isCurrentUser) ForestGreen else BorderSlate
                        ),
                        modifier = Modifier
                            .widthIn(max = 760.dp)
                            .fillMaxWidth()
                            .testTag("leaderboard_row_${entry.memberUid}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(CircleShape)
                                    .background(if (isTopThree) PremiumGoldContainer else InfoContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "#${entry.rank}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isTopThree) PremiumGoldDark else InfoBlue
                                )
                            }

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isCurrentUser) {
                                        PillBadge("You", ForestGreenContainer, ForestGreen)
                                    }
                                }
                                Text(
                                    text = "${entry.approvedTasksCount} approved • Auto ${PointsCalculator.formatPoints(entry.autoPointsTotal)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = PointsCalculator.formatPoints(entry.totalPoints),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = ForestGreen
                                )
                                if (entry.adjustmentDeltaTotal != 0.0) {
                                    val sign = if (entry.adjustmentDeltaTotal > 0) "+" else ""
                                    PillBadge(
                                        text = "Adj $sign${PointsCalculator.round2(entry.adjustmentDeltaTotal)}",
                                        containerColor = if (entry.adjustmentDeltaTotal > 0) SuccessContainer else MaterialTheme.colorScheme.errorContainer,
                                        contentColor = if (entry.adjustmentDeltaTotal > 0) SuccessGreen else DangerRed
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (bundle.pointTransactions.isNotEmpty()) {
                item {
                    Spacer(Modifier.size(4.dp))
                    SectionHeader(
                        title = "Recent Points Activity (${bundle.pointTransactions.size})",
                        subtitle = "Only Admin-approved work awards finalized points",
                        modifier = Modifier.widthIn(max = 760.dp)
                    )
                }
                items(bundle.pointTransactions.take(15), key = { it.id }) { tx ->
                    Card(
                        shape = MaterialTheme.shapes.medium,
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, BorderSlate),
                        modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${tx.memberName} • ${tx.taskTitle}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val detail = buildString {
                                    append("Auto ${PointsCalculator.formatPoints(tx.autoPoints)}")
                                    tx.manualAdjustedPoints?.let {
                                        append(" • Adjusted ${PointsCalculator.formatPoints(it)}")
                                    }
                                    append(" • ${IstTime.formatMillisIst(tx.awardedAtMillis)}")
                                }
                                Text(
                                    detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                tx.adjustmentReason?.let { reason ->
                                    Text("Reason: $reason", style = MaterialTheme.typography.labelSmall, color = ForestGreen)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            PillBadge(
                                text = PointsCalculator.formatPoints(tx.finalPoints),
                                containerColor = SuccessContainer,
                                contentColor = SuccessGreen
                            )
                        }
                    }
                }
            }
        }
    }
}
