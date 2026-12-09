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
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.EmojiEvents
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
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
import com.example.data.model.TeamMember
import com.example.ui.components.LeaderboardAdjustmentDialog
import com.example.ui.components.MemberAvatarBadge
import com.example.ui.components.PastelHeroBrush
import com.example.ui.components.PillBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.TeamFlowButtonShape
import com.example.ui.components.TeamFlowCardShape
import com.example.ui.components.TeamFlowEmptyState
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.LimeGreen
import com.example.ui.theme.LimeGreenText
import com.example.ui.theme.PrimaryBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SecondaryText
import com.example.ui.theme.SoftBackground
import com.example.ui.theme.SoftBorder
import com.example.ui.theme.SoftGrey
import com.example.ui.theme.SoftGreyText
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.SoftLavenderText
import com.example.ui.theme.SoftLimeContainer
import com.example.ui.theme.SoftPeach
import com.example.ui.theme.SoftPink
import com.example.ui.theme.SoftRedContainer
import com.example.ui.theme.SoftRedText
import com.example.ui.viewmodel.WorkspaceDataBundle
import com.example.util.IstTime
import com.example.util.LeaderboardEntry
import com.example.util.LeaderboardPeriod
import com.example.util.PointsCalculator

@Composable
fun LeaderboardScreen(
    bundle: WorkspaceDataBundle,
    currentUserId: String,
    onAdjustLeaderboardPoints: (TeamMember, Double, String) -> Unit = { _, _, _ -> }
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var adjustingTarget by remember { mutableStateOf<Pair<TeamMember, LeaderboardEntry>?>(null) }
    val period = LeaderboardPeriod.entries.getOrElse(selectedTab) { LeaderboardPeriod.LIFETIME }

    val entries = remember(period, bundle.pointTransactions, bundle.members, bundle.pointAdjustments) {
        PointsCalculator.computeLeaderboard(
            period = period,
            transactions = bundle.pointTransactions,
            members = bundle.members,
            pointAdjustments = bundle.pointAdjustments
        )
    }

    val manualAdjustments = remember(bundle.pointAdjustments) {
        bundle.pointAdjustments
            .filter { it.adjustmentType == "LEADERBOARD_MANUAL" || it.taskId == "LEADERBOARD_MANUAL" }
            .sortedByDescending { it.createdAt?.seconds ?: 0L }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SoftBackground)
            .testTag("leaderboard_screen"),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        TabRow(
            selectedTabIndex = selectedTab,
            containerColor = PureWhite,
            contentColor = PrimaryBlack,
            indicator = { tabPositions ->
                tabPositions.getOrNull(selectedTab)?.let { pos ->
                    TabRowDefaults.SecondaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(pos),
                        color = PrimaryBlack
                    )
                }
            },
            divider = { HorizontalDivider(color = SoftBorder) }
        ) {
            LeaderboardPeriod.entries.forEachIndexed { idx, p ->
                Tab(
                    selected = selectedTab == idx,
                    onClick = { selectedTab = idx },
                    selectedContentColor = PrimaryBlack,
                    unselectedContentColor = SecondaryText,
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
                    shape = TeamFlowCardShape,
                    colors = CardDefaults.cardColors(containerColor = SoftPeach),
                    border = BorderStroke(1.dp, SoftBorder),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier
                        .widthIn(max = 820.dp)
                        .fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(PastelHeroBrush)
                            .padding(18.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(PureWhite),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EmojiEvents,
                                contentDescription = "Leaderboard Trophy",
                                tint = PrimaryBlack,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${period.label} Leaderboard",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = PrimaryBlack
                            )
                            Text(
                                text = period.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = PrimaryBlack.copy(alpha = 0.75f)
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
                        modifier = Modifier.widthIn(max = 820.dp)
                    )
                }
            } else {
                items(entries, key = { it.memberUid }) { entry ->
                    val isCurrentUser = entry.memberUid == currentUserId
                    val memberRecord = bundle.members.firstOrNull { it.uid == entry.memberUid }
                    val rankBg = when (entry.rank) {
                        1 -> SoftPeach
                        2 -> SoftPink
                        3 -> SoftLavender
                        else -> SoftGrey
                    }
                    val rankFg = when (entry.rank) {
                        1, 2, 3 -> PrimaryBlack
                        else -> SoftGreyText
                    }
                    Card(
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(
                            containerColor = if (isCurrentUser) SoftLavender.copy(alpha = 0.45f) else PureWhite
                        ),
                        border = BorderStroke(
                            width = if (isCurrentUser) 1.5.dp else 1.dp,
                            color = if (isCurrentUser) PrimaryBlack else SoftBorder
                        ),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier
                            .widthIn(max = 820.dp)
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
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(rankBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "#${entry.rank}",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = rankFg
                                )
                            }

                            MemberAvatarBadge(name = entry.displayName, size = 38.dp)

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = entry.displayName,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = PrimaryBlack,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (isCurrentUser) {
                                        PillBadge("You", PrimaryBlack, PureWhite)
                                    }
                                }
                                Text(
                                    text = "${entry.approvedTasksCount} approved • Auto ${PointsCalculator.formatPoints(entry.autoPointsTotal)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                            }

                            Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = PointsCalculator.formatPoints(entry.totalPoints),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentPurple
                                )
                                if (entry.adjustmentDeltaTotal != 0.0) {
                                    val sign = if (entry.adjustmentDeltaTotal > 0) "+" else ""
                                    PillBadge(
                                        text = "Adj $sign${PointsCalculator.round2(entry.adjustmentDeltaTotal)}",
                                        containerColor = if (entry.adjustmentDeltaTotal > 0) SoftLimeContainer else SoftRedContainer,
                                        contentColor = if (entry.adjustmentDeltaTotal > 0) LimeGreenText else SoftRedText
                                    )
                                }
                                if (bundle.isAdmin && memberRecord != null) {
                                    OutlinedButton(
                                        onClick = { adjustingTarget = memberRecord to entry },
                                        shape = TeamFlowButtonShape,
                                        border = BorderStroke(1.dp, SoftBorder),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = PrimaryBlack),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                        modifier = Modifier.testTag("leaderboard_adjust_${entry.memberUid}")
                                    ) {
                                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Adjust", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (manualAdjustments.isNotEmpty()) {
                item {
                    Spacer(Modifier.size(4.dp))
                    SectionHeader(
                        title = "Manual Leaderboard Adjustments (${manualAdjustments.size})",
                        subtitle = "Admin-audited bonus or penalty point entries",
                        modifier = Modifier.widthIn(max = 820.dp)
                    )
                }
                items(manualAdjustments.take(15), key = { it.id }) { adj ->
                    val deltaVal = adj.deltaPoints ?: 0.0
                    val deltaSign = if (deltaVal > 0.0) "+" else ""
                    Card(
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SoftBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    "${adj.memberName} • by ${adj.adjustedByName}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = PrimaryBlack
                                )
                                Text(
                                    adj.reason,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = SecondaryText
                                )
                                Text(
                                    IstTime.formatTimestamp(adj.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SecondaryText
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            PillBadge(
                                text = "$deltaSign${PointsCalculator.round2(deltaVal)} pts",
                                containerColor = if (deltaVal >= 0.0) SoftLimeContainer else SoftRedContainer,
                                contentColor = if (deltaVal >= 0.0) LimeGreenText else SoftRedText
                            )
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
                        modifier = Modifier.widthIn(max = 820.dp)
                    )
                }
                items(bundle.pointTransactions.take(15), key = { it.id }) { tx ->
                    Card(
                        shape = TeamFlowCardShape,
                        colors = CardDefaults.cardColors(containerColor = PureWhite),
                        border = BorderStroke(1.dp, SoftBorder),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                        modifier = Modifier.widthIn(max = 820.dp).fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                MemberAvatarBadge(name = tx.memberName, size = 34.dp)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${tx.memberName} • ${tx.taskTitle}",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = PrimaryBlack,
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
                                        color = SecondaryText
                                    )
                                    tx.adjustmentReason?.let { reason ->
                                        Text("Reason: $reason", style = MaterialTheme.typography.labelSmall, color = SoftLavenderText)
                                    }
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            PillBadge(
                                text = PointsCalculator.formatPoints(tx.finalPoints),
                                containerColor = LimeGreen,
                                contentColor = LimeGreenText
                            )
                        }
                    }
                }
            }
        }
    }

    adjustingTarget?.let { (member, entry) ->
        LeaderboardAdjustmentDialog(
            member = member,
            currentPoints = entry.totalPoints,
            onDismiss = { adjustingTarget = null },
            onConfirm = { delta, reason ->
                onAdjustLeaderboardPoints(member, delta, reason)
                adjustingTarget = null
            }
        )
    }
}

