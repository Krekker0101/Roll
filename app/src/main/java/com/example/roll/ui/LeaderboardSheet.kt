package com.example.roll.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.roll.core.BallSkin
import com.example.roll.core.GameLocation
import com.example.roll.data.LocationBestStats
import com.example.roll.data.ScoreEntry
import com.example.ui.theme.RollBlue
import com.example.ui.theme.RollGraphite
import com.example.ui.theme.RollGraphiteDark
import com.example.ui.theme.RollLightGray
import com.example.ui.theme.RollMediumGray
import com.example.ui.theme.RollSurfacePure
import com.example.ui.theme.RollTurquoise
import com.example.ui.theme.RollTurquoiseDeep
import com.example.ui.theme.RollWarningOrange
import com.example.ui.theme.RollWarningRed
import com.example.ui.theme.RollWhite
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun LeaderboardSheet(
    state: LeaderboardUiState,
    activeLocation: GameLocation,
    onSelectTab: (LeaderboardTab) -> Unit,
    onSelectMetric: (LeaderboardMetric) -> Unit,
    onSelectFilter: (String?) -> Unit,
    onSelectLocationToPlay: (GameLocation) -> Unit,
    onClearScores: (String?) -> Unit,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onSyncCloud: () -> Unit,
    onRetryCloud: () -> Unit,
    onDismiss: () -> Unit,
) {
    var showClearConfirm by remember { mutableStateOf(false) }

    val locationSwatches = remember {
        fun srgb(v: Float): Float = Math.pow(v.coerceIn(0f, 1f).toDouble(), 1.0 / 2.2).toFloat()
        GameLocation.entries.associateWith { loc ->
            val top = Color(srgb(loc.skyHorizon[0]), srgb(loc.skyHorizon[1]), srgb(loc.skyHorizon[2]))
            val track = Color(srgb(loc.trackBase[0]), srgb(loc.trackBase[1]), srgb(loc.trackBase[2]))
            Brush.verticalGradient(listOf(top, track))
        }
    }

    val ballColors = remember {
        fun srgb(v: Float): Float = Math.pow(v.coerceIn(0f, 1f).toDouble(), 1.0 / 2.2).toFloat()
        BallSkin.ALL.associate { skin ->
            skin.id to Color(srgb(skin.primaryColor[0]), srgb(skin.primaryColor[1]), srgb(skin.primaryColor[2]))
        }
    }

    val heroBrush = remember {
        Brush.linearGradient(listOf(RollGraphite, RollGraphiteDark))
    }

    val hasAnyDataToClear = when (state.activeTab) {
        LeaderboardTab.CLOUD -> false
        LeaderboardTab.RANKINGS -> {
            if (state.selectedLocationFilterId != null) state.entries.isNotEmpty()
            else state.totalRuns > 0 || state.globalBest > 0
        }
        LeaderboardTab.LOCATIONS -> state.totalRuns > 0 || state.globalBest > 0
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RollGraphite.copy(alpha = 0.42f))
            .clickable(onClick = onDismiss)
            .testTag("leaderboard_sheet"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.86f)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = RollSurfacePure,
            shadowElevation = 24.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                    .padding(horizontal = 22.dp, vertical = 18.dp),
            ) {
                // Drag handle
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterHorizontally)
                        .width(40.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(RollLightGray),
                )
                Spacer(modifier = Modifier.height(14.dp))

                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(RollWarningOrange.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = RollWarningOrange,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.leaderboard),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = RollGraphite,
                                    letterSpacing = 2.sp,
                                    fontSize = 18.sp,
                                ),
                            )
                            Text(
                                text = if (state.activeTab == LeaderboardTab.CLOUD) {
                                    stringResource(R.string.cloud_records_subtitle)
                                } else {
                                    stringResource(R.string.local_records_subtitle)
                                },
                                style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                            )
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (hasAnyDataToClear) {
                            IconButton(
                                onClick = { showClearConfirm = true },
                                modifier = Modifier.testTag("leaderboard_clear_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = stringResource(R.string.clear_scores_desc),
                                    tint = RollMediumGray,
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_leaderboard_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close_button_desc),
                                tint = RollGraphite,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Summary Hero Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(heroBrush)
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                ) {
                    val isCloudSignedIn = state.activeTab == LeaderboardTab.CLOUD && state.cloudAuth.isSignedIn
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HeroStat(
                            label = stringResource(R.string.global_best),
                            value = if (isCloudSignedIn) "${state.cloudTopScore}m" else "${state.globalBest}m",
                            accent = RollTurquoise,
                            modifier = Modifier.weight(1.1f),
                        )
                        HeroDivider()
                        HeroStat(
                            label = stringResource(R.string.top_combo_label),
                            value = if (isCloudSignedIn) {
                                if (state.cloudTopCombo > 0) "${state.cloudTopCombo}×" else "—"
                            } else {
                                if (state.bestCombo > 0) "${state.bestCombo}×" else "—"
                            },
                            accent = RollWarningOrange,
                            modifier = Modifier.weight(1.0f),
                        )
                        HeroDivider()
                        HeroStat(
                            label = if (isCloudSignedIn) {
                                stringResource(R.string.players_label)
                            } else {
                                stringResource(R.string.total_runs)
                            },
                            value = if (isCloudSignedIn) "${state.cloudPlayerCount}" else "${state.totalRuns}",
                            accent = RollBlue,
                            modifier = Modifier.weight(0.9f),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                // Three-Tab Switcher: Local / Cloud / Tracks
                Surface(
                    shape = CircleShape,
                    color = RollWhite,
                    border = BorderStroke(1.dp, RollLightGray),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(4.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        TabPill(
                            title = stringResource(R.string.tab_local),
                            selected = state.activeTab == LeaderboardTab.RANKINGS,
                            onClick = { onSelectTab(LeaderboardTab.RANKINGS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("leaderboard_tab_rankings"),
                        )
                        TabPill(
                            title = stringResource(R.string.tab_cloud),
                            selected = state.activeTab == LeaderboardTab.CLOUD,
                            onClick = { onSelectTab(LeaderboardTab.CLOUD) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("leaderboard_tab_cloud"),
                        )
                        TabPill(
                            title = stringResource(R.string.tab_tracks),
                            selected = state.activeTab == LeaderboardTab.LOCATIONS,
                            onClick = { onSelectTab(LeaderboardTab.LOCATIONS) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("leaderboard_tab_locations"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                AnimatedContent(
                    targetState = state.activeTab,
                    transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                    label = "leaderboardTabContent",
                    modifier = Modifier.weight(1f),
                ) { tab ->
                    when (tab) {
                        LeaderboardTab.RANKINGS -> {
                            RankingsTabContent(
                                state = state,
                                locationSwatches = locationSwatches,
                                ballColors = ballColors,
                                onSelectMetric = onSelectMetric,
                                onSelectFilter = onSelectFilter,
                            )
                        }
                        LeaderboardTab.CLOUD -> {
                            CloudTabContent(
                                state = state,
                                locationSwatches = locationSwatches,
                                ballColors = ballColors,
                                onSelectMetric = onSelectMetric,
                                onSelectFilter = onSelectFilter,
                                onSignInClick = onSignInGoogle,
                                onSignOutClick = onSignOutGoogle,
                                onSyncCloud = onSyncCloud,
                                onRetryCloud = onRetryCloud,
                            )
                        }
                        LeaderboardTab.LOCATIONS -> {
                            LocationsTabContent(
                                state = state,
                                activeLocation = activeLocation,
                                locationSwatches = locationSwatches,
                                onSelectLocationToPlay = onSelectLocationToPlay,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearConfirm) {
        val filterLoc = state.selectedLocationFilterId?.let { GameLocation.fromId(it) }
        val isLocationScoped = state.activeTab == LeaderboardTab.RANKINGS && filterLoc != null
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            containerColor = RollSurfacePure,
            title = {
                Text(
                    text = if (isLocationScoped) {
                        stringResource(R.string.clear_location_title, filterLoc.title)
                    } else {
                        stringResource(R.string.clear_all_title)
                    },
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = RollGraphite,
                        fontWeight = FontWeight.Bold,
                    ),
                )
            },
            text = {
                Text(
                    text = if (isLocationScoped) {
                        stringResource(R.string.clear_location_body)
                    } else {
                        stringResource(R.string.clear_all_body)
                    },
                    style = MaterialTheme.typography.bodyMedium.copy(color = RollMediumGray),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirm = false
                        onClearScores(if (isLocationScoped) filterLoc.id else null)
                    },
                    modifier = Modifier.testTag("confirm_clear_scores_button"),
                ) {
                    Text(
                        text = stringResource(R.string.clear_confirm),
                        color = RollWarningRed,
                        fontWeight = FontWeight.Bold,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) {
                    Text(
                        text = stringResource(R.string.cancel),
                        color = RollGraphite,
                    )
                }
            },
        )
    }
}

@Composable
private fun HeroStat(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.copy(
                color = accent,
                fontWeight = FontWeight.Bold,
                fontSize = 22.sp,
            ),
            maxLines = 1,
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                color = RollWhite.copy(alpha = 0.66f),
                letterSpacing = 1.sp,
                fontSize = 10.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun HeroDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(30.dp)
            .background(Color.White.copy(alpha = 0.14f)),
    )
}

@Composable
private fun TabPill(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (selected) RollGraphite else Color.Transparent,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(
                    color = if (selected) RollWhite else RollMediumGray,
                    letterSpacing = 1.2.sp,
                    fontSize = 12.sp,
                ),
            )
        }
    }
}

@Composable
private fun RankingsTabContent(
    state: LeaderboardUiState,
    locationSwatches: Map<GameLocation, Brush>,
    ballColors: Map<String, Color>,
    onSelectMetric: (LeaderboardMetric) -> Unit,
    onSelectFilter: (String?) -> Unit,
) {
    Column(modifier = Modifier.fillMaxSize()) {
        MetricToggleRow(
            activeMetric = state.activeMetric,
            onSelectMetric = onSelectMetric,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Horizontal biome filter chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LeaderboardFilterChip(
                label = stringResource(R.string.filter_all),
                swatch = null,
                selected = state.selectedLocationFilterId == null,
                onClick = { onSelectFilter(null) },
                modifier = Modifier.testTag("leaderboard_filter_all"),
            )
            GameLocation.entries.forEach { loc ->
                LeaderboardFilterChip(
                    label = loc.title,
                    swatch = locationSwatches[loc],
                    selected = state.selectedLocationFilterId == loc.id,
                    onClick = { onSelectFilter(loc.id) },
                    modifier = Modifier.testTag("leaderboard_filter_${loc.id}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        if (state.entries.isEmpty()) {
            EmptyLeaderboardState(
                location = state.selectedLocationFilterId?.let { GameLocation.fromId(it) },
                isComboMode = state.activeMetric == LeaderboardMetric.COMBO,
            )
        } else {
            val showingAll = state.selectedLocationFilterId == null
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                itemsIndexed(
                    items = state.entries,
                    key = { _, entry -> entry.id },
                ) { index, entry ->
                    val rank = index + 1
                    val isLatest = state.latestRunId != null && entry.id == state.latestRunId
                    ScoreRankRow(
                        rank = rank,
                        entry = entry,
                        metric = state.activeMetric,
                        showLocation = showingAll,
                        isLatest = isLatest,
                        locationSwatches = locationSwatches,
                        ballColor = ballColors[entry.ballId] ?: RollTurquoise,
                    )
                }
            }
        }
    }
}

@Composable
private fun ScoreRankRow(
    rank: Int,
    entry: ScoreEntry,
    metric: LeaderboardMetric,
    showLocation: Boolean,
    isLatest: Boolean,
    locationSwatches: Map<GameLocation, Brush>,
    ballColor: Color,
) {
    val loc = remember(entry.locationId) { GameLocation.fromId(entry.locationId) }
    val dateLabel = remember(entry.timestampMs) { formatRelativeDate(entry.timestampMs) }

    val badgeBg = when (rank) {
        1 -> RollWarningOrange
        2 -> RollBlue
        3 -> Color(0xFFB38A62)
        else -> RollLightGray.copy(alpha = 0.65f)
    }
    val badgeFg = if (rank <= 3) RollSurfacePure else RollGraphite

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("leaderboard_row_$rank"),
        shape = RoundedCornerShape(18.dp),
        color = if (isLatest) RollTurquoise.copy(alpha = 0.10f) else RollWhite,
        border = BorderStroke(
            width = if (isLatest) 1.5.dp else 1.dp,
            color = if (isLatest) RollTurquoise else RollLightGray.copy(alpha = 0.85f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(badgeBg),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "$rank",
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = badgeFg,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp,
                    ),
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (showLocation) {
                        locationSwatches[loc]?.let { swatch ->
                            Box(
                                modifier = Modifier
                                    .size(11.dp)
                                    .clip(CircleShape)
                                    .background(swatch),
                            )
                        }
                        Text(
                            text = loc.title,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = RollGraphite,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(CircleShape)
                                .background(ballColor),
                        )
                        Text(
                            text = BallSkin.byId(entry.ballId).name,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                color = RollGraphite,
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (isLatest) {
                        Surface(
                            shape = CircleShape,
                            color = RollTurquoise,
                        ) {
                            Text(
                                text = stringResource(R.string.badge_new),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = RollSurfacePure,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                ),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = dateLabel,
                        style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                    )
                    if (metric == LeaderboardMetric.SCORE && entry.maxCombo > 0) {
                        ComboStreakChip(maxCombo = entry.maxCombo)
                    } else if (metric == LeaderboardMetric.COMBO && entry.comboBonusPoints > 0) {
                        Text(
                            text = stringResource(R.string.combo_pts_fmt, entry.comboBonusPoints),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = RollWarningOrange,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                    }
                    if (entry.crystalsEarned > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Diamond,
                                contentDescription = null,
                                tint = RollTurquoise,
                                modifier = Modifier.size(11.dp),
                            )
                            Text(
                                text = "+${entry.crystalsEarned}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = RollMediumGray,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                if (metric == LeaderboardMetric.SCORE) {
                    Text(
                        text = "${entry.distanceMeters}m",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = if (rank == 1) RollWarningOrange else RollGraphite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        ),
                    )
                } else {
                    Text(
                        text = "${entry.maxCombo}×",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = if (rank == 1) RollWarningOrange else RollGraphite,
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                        ),
                    )
                    Text(
                        text = "${entry.distanceMeters}m",
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RollMediumGray,
                            fontSize = 10.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun LocationsTabContent(
    state: LeaderboardUiState,
    activeLocation: GameLocation,
    locationSwatches: Map<GameLocation, Brush>,
    onSelectLocationToPlay: (GameLocation) -> Unit,
) {
    val maxBest = state.globalBest.coerceAtLeast(1)
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(
            items = GameLocation.entries,
            key = { _, loc -> loc.id },
        ) { _, loc ->
            val stats = state.locationStats[loc.id]
            LocationBestCard(
                location = loc,
                stats = stats,
                isActive = loc == activeLocation,
                globalMax = maxBest,
                swatch = locationSwatches[loc],
                onClick = { onSelectLocationToPlay(loc) },
            )
        }
    }
}

@Composable
private fun LocationBestCard(
    location: GameLocation,
    stats: LocationBestStats?,
    isActive: Boolean,
    globalMax: Int,
    swatch: Brush?,
    onClick: () -> Unit,
) {
    val best = stats?.bestDistance ?: 0
    val runs = stats?.runCount ?: 0
    val crystals = stats?.totalCrystals ?: 0
    val progress = if (best > 0) (best.toFloat() / globalMax.toFloat()).coerceIn(0.04f, 1f) else 0f
    val barBrush = remember { Brush.horizontalGradient(listOf(RollBlue, RollTurquoise)) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("location_pb_card_${location.id}"),
        shape = RoundedCornerShape(20.dp),
        color = if (isActive) RollTurquoise.copy(alpha = 0.08f) else RollWhite,
        border = BorderStroke(
            width = if (isActive) 1.5.dp else 1.dp,
            color = if (isActive) RollTurquoise else RollLightGray.copy(alpha = 0.9f),
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(swatch ?: Brush.verticalGradient(listOf(RollBlue, RollGraphite))),
                )
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = location.title,
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = RollGraphite,
                                fontWeight = FontWeight.Bold,
                            ),
                            maxLines = 1,
                        )
                        if (isActive) {
                            Surface(
                                shape = CircleShape,
                                color = RollGraphite,
                            ) {
                                Text(
                                    text = stringResource(R.string.active_location_badge),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = RollWhite,
                                        fontSize = 9.sp,
                                    ),
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                    Text(
                        text = location.subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                        maxLines = 1,
                    )
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (best > 0) "${best}m" else "—",
                        style = MaterialTheme.typography.titleMedium.copy(
                            color = if (best > 0 && best == globalMax) RollWarningOrange else RollGraphite,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = stringResource(R.string.personal_best_short),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RollMediumGray,
                            fontSize = 9.sp,
                            letterSpacing = 0.8.sp,
                        ),
                    )
                }
            }

            // Progress bar relative to global best
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(CircleShape)
                    .background(RollLightGray.copy(alpha = 0.7f)),
            ) {
                if (progress > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(5.dp)
                            .clip(CircleShape)
                            .background(barBrush),
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.runs_count_fmt, runs),
                        style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                    )
                    if ((stats?.bestCombo ?: 0) > 0) {
                        ComboStreakChip(maxCombo = stats?.bestCombo ?: 0)
                    }
                    if (crystals > 0) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Diamond,
                                contentDescription = null,
                                tint = RollTurquoise,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "$crystals",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = RollMediumGray,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = stringResource(R.string.select_location_action),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RollTurquoiseDeep,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = RollTurquoiseDeep,
                        modifier = Modifier.size(14.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyLeaderboardState(
    location: GameLocation?,
    isComboMode: Boolean = false,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 200.dp)
            .padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(RollWhite),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = if (location == null) Icons.Rounded.EmojiEvents else Icons.Rounded.Map,
                contentDescription = null,
                tint = RollLightGray,
                modifier = Modifier.size(32.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = when {
                isComboMode -> stringResource(R.string.empty_combos_title)
                location == null -> stringResource(R.string.empty_leaderboard_title)
                else -> stringResource(R.string.empty_location_title, location.title)
            },
            style = MaterialTheme.typography.titleMedium.copy(
                color = RollGraphite,
                fontWeight = FontWeight.SemiBold,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = if (isComboMode) {
                stringResource(R.string.empty_combos_tip)
            } else {
                stringResource(R.string.empty_leaderboard_tip)
            },
            style = MaterialTheme.typography.bodyMedium.copy(color = RollMediumGray),
            textAlign = TextAlign.Center,
        )
    }
}

private fun formatRelativeDate(timestampMs: Long): String {
    val nowCal = Calendar.getInstance()
    val entryCal = Calendar.getInstance().apply { timeInMillis = timestampMs }
    val sameYear = nowCal.get(Calendar.YEAR) == entryCal.get(Calendar.YEAR)
    val dayDiff = nowCal.get(Calendar.DAY_OF_YEAR) - entryCal.get(Calendar.DAY_OF_YEAR)
    return when {
        sameYear && dayDiff == 0 -> {
            SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMs))
        }
        sameYear && dayDiff == 1 -> "Yesterday"
        sameYear -> SimpleDateFormat("MMM d", Locale.getDefault()).format(Date(timestampMs))
        else -> SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(timestampMs))
    }
}
