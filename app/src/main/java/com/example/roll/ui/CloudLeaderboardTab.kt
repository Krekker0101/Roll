package com.example.roll.ui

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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import com.example.roll.cloud.CloudLeaderboardEntry
import com.example.roll.core.BallSkin
import com.example.roll.core.GameLocation
import com.example.ui.theme.RollBlue
import com.example.ui.theme.RollGraphite
import com.example.ui.theme.RollLightGray
import com.example.ui.theme.RollMediumGray
import com.example.ui.theme.RollSurfacePure
import com.example.ui.theme.RollTurquoise
import com.example.ui.theme.RollTurquoiseDeep
import com.example.ui.theme.RollWarningOrange
import com.example.ui.theme.RollWarningRed
import com.example.ui.theme.RollWhite

@Composable
internal fun MetricToggleRow(
    activeMetric: LeaderboardMetric,
    onSelectMetric: (LeaderboardMetric) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        MetricPill(
            label = stringResource(R.string.metric_high_score),
            selected = activeMetric == LeaderboardMetric.SCORE,
            accent = RollTurquoise,
            icon = Icons.Rounded.EmojiEvents,
            onClick = { onSelectMetric(LeaderboardMetric.SCORE) },
            modifier = Modifier
                .weight(1f)
                .testTag("leaderboard_metric_score"),
        )
        MetricPill(
            label = stringResource(R.string.metric_top_combo),
            selected = activeMetric == LeaderboardMetric.COMBO,
            accent = RollWarningOrange,
            icon = Icons.Rounded.LocalFireDepartment,
            onClick = { onSelectMetric(LeaderboardMetric.COMBO) },
            modifier = Modifier
                .weight(1f)
                .testTag("leaderboard_metric_combo"),
        )
    }
}

@Composable
private fun MetricPill(
    label: String,
    selected: Boolean,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(48.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accent.copy(alpha = 0.14f) else RollWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) accent else RollLightGray,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (selected) accent else RollMediumGray,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (selected) RollGraphite else RollMediumGray,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                    letterSpacing = 0.8.sp,
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun CloudTabContent(
    state: LeaderboardUiState,
    locationSwatches: Map<GameLocation, Brush>,
    ballColors: Map<String, Color>,
    onSelectMetric: (LeaderboardMetric) -> Unit,
    onSelectFilter: (String?) -> Unit,
    onSignInClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onSyncCloud: () -> Unit,
    onRetryCloud: () -> Unit,
) {
    val auth = state.cloudAuth
    if (!auth.isSignedIn) {
        CloudSignInCard(
            isSigningIn = auth.isSigningIn,
            errorMessage = auth.authError,
            onSignInClick = onSignInClick,
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Signed-in status & sync strip
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = RollWhite,
            border = BorderStroke(1.dp, RollLightGray),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(RollTurquoise.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDone,
                        contentDescription = null,
                        tint = RollTurquoiseDeep,
                        modifier = Modifier.size(16.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = auth.displayName.ifBlank { "Roller" },
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = RollGraphite,
                            fontWeight = FontWeight.Bold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val subtitle = auth.authError
                        ?: auth.statusMessage
                        ?: stringResource(R.string.cloud_records_subtitle)
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = if (auth.authError != null) RollWarningRed else RollMediumGray,
                            fontSize = 10.sp,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                TextButton(
                    onClick = onSyncCloud,
                    enabled = !auth.isSyncing,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cloud_sync_button"),
                ) {
                    if (auth.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(14.dp),
                            strokeWidth = 2.dp,
                            color = RollTurquoiseDeep,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.CloudSync,
                            contentDescription = stringResource(R.string.sync_cloud_desc),
                            tint = RollTurquoiseDeep,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                    Spacer(modifier = Modifier.size(4.dp))
                    Text(
                        text = if (auth.isSyncing) {
                            stringResource(R.string.syncing)
                        } else {
                            stringResource(R.string.sync_now)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RollTurquoiseDeep,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        ),
                    )
                }
                IconButton(
                    onClick = onSignOutClick,
                    modifier = Modifier.testTag("cloud_sign_out_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                        contentDescription = stringResource(R.string.sign_out_desc),
                        tint = RollMediumGray,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        MetricToggleRow(
            activeMetric = state.activeMetric,
            onSelectMetric = onSelectMetric,
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Biome filter chips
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
                modifier = Modifier.testTag("cloud_filter_all"),
            )
            GameLocation.entries.forEach { loc ->
                LeaderboardFilterChip(
                    label = loc.title,
                    swatch = locationSwatches[loc],
                    selected = state.selectedLocationFilterId == loc.id,
                    onClick = { onSelectFilter(loc.id) },
                    modifier = Modifier.testTag("cloud_filter_${loc.id}"),
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        when {
            state.cloudLoading && state.cloudEntries.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        color = RollTurquoise,
                        strokeWidth = 3.dp,
                    )
                }
            }
            state.cloudError != null && state.cloudEntries.isEmpty() -> {
                CloudErrorState(
                    message = state.cloudError,
                    onRetry = onRetryCloud,
                )
            }
            state.cloudEntries.isEmpty() -> {
                CloudEmptyState(
                    isComboMode = state.activeMetric == LeaderboardMetric.COMBO,
                    onSyncClick = onSyncCloud,
                )
            }
            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    itemsIndexed(
                        items = state.cloudEntries,
                        key = { _, entry -> entry.id.ifBlank { "${entry.userId}_${entry.locationId}" } },
                    ) { index, entry ->
                        val rank = index + 1
                        val isMe = entry.userId == auth.userId
                        CloudScoreRankRow(
                            rank = rank,
                            entry = entry,
                            metric = state.activeMetric,
                            isCurrentUser = isMe,
                            showLocation = state.selectedLocationFilterId == null,
                            locationSwatches = locationSwatches,
                            ballColor = ballColors[entry.ballId] ?: RollTurquoise,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudSignInCard(
    isSigningIn: Boolean,
    errorMessage: String?,
    onSignInClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = RollWhite,
            border = BorderStroke(1.dp, RollLightGray),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(RollTurquoise.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudQueue,
                        contentDescription = null,
                        tint = RollTurquoiseDeep,
                        modifier = Modifier.size(32.dp),
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = stringResource(R.string.cloud_sign_in_title),
                    style = MaterialTheme.typography.titleMedium.copy(
                        color = RollGraphite,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = stringResource(R.string.cloud_sign_in_body),
                    style = MaterialTheme.typography.bodySmall.copy(
                        color = RollMediumGray,
                        lineHeight = 18.sp,
                    ),
                    textAlign = TextAlign.Center,
                )
                if (!errorMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.labelSmall.copy(color = RollWarningRed),
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(modifier = Modifier.height(20.dp))
                Button(
                    onClick = onSignInClick,
                    enabled = !isSigningIn,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RollGraphite,
                        contentColor = RollWhite,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("cloud_sign_in_button"),
                ) {
                    if (isSigningIn) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = RollWhite,
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                        Text(
                            text = stringResource(R.string.signing_in),
                            style = MaterialTheme.typography.labelLarge.copy(letterSpacing = 0.8.sp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = RollTurquoise,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.size(8.dp))
                        Text(
                            text = stringResource(R.string.sign_in_google),
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.5.sp,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CloudScoreRankRow(
    rank: Int,
    entry: CloudLeaderboardEntry,
    metric: LeaderboardMetric,
    isCurrentUser: Boolean,
    showLocation: Boolean,
    locationSwatches: Map<GameLocation, Brush>,
    ballColor: Color,
) {
    val loc = remember(entry.locationId) { GameLocation.fromId(entry.locationId) }
    val ballName = remember(entry.ballId) { BallSkin.byId(entry.ballId).name }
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
            .testTag("cloud_leaderboard_row_$rank"),
        shape = RoundedCornerShape(18.dp),
        color = if (isCurrentUser) RollTurquoise.copy(alpha = 0.10f) else RollWhite,
        border = BorderStroke(
            width = if (isCurrentUser) 1.5.dp else 1.dp,
            color = if (isCurrentUser) RollTurquoise else RollLightGray.copy(alpha = 0.85f),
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
                    Text(
                        text = entry.displayName,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = RollGraphite,
                            fontWeight = FontWeight.SemiBold,
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (isCurrentUser) {
                        Surface(
                            shape = CircleShape,
                            color = RollTurquoise,
                        ) {
                            Text(
                                text = stringResource(R.string.badge_you),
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
                    if (showLocation) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            locationSwatches[loc]?.let { swatch ->
                                Box(
                                    modifier = Modifier
                                        .size(9.dp)
                                        .clip(CircleShape)
                                        .background(swatch),
                                )
                            }
                            Text(
                                text = loc.title,
                                style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                                maxLines = 1,
                            )
                        }
                    } else {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(9.dp)
                                    .clip(CircleShape)
                                    .background(ballColor),
                            )
                            Text(
                                text = ballName,
                                style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                                maxLines = 1,
                            )
                        }
                    }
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
                    } else if (entry.crystalsEarned > 0) {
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
                                style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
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
internal fun ComboStreakChip(maxCombo: Int) {
    Surface(
        shape = CircleShape,
        color = RollWarningOrange.copy(alpha = 0.14f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.LocalFireDepartment,
                contentDescription = null,
                tint = RollWarningOrange,
                modifier = Modifier.size(10.dp),
            )
            Text(
                text = "${maxCombo}×",
                style = MaterialTheme.typography.labelSmall.copy(
                    color = RollWarningOrange,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
        }
    }
}

@Composable
private fun CloudEmptyState(
    isComboMode: Boolean,
    onSyncClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp)
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = if (isComboMode) Icons.Rounded.LocalFireDepartment else Icons.Rounded.CloudQueue,
            contentDescription = null,
            tint = RollLightGray,
            modifier = Modifier.size(40.dp),
        )
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = stringResource(R.string.empty_cloud_title),
            style = MaterialTheme.typography.titleSmall.copy(
                color = RollGraphite,
                fontWeight = FontWeight.SemiBold,
            ),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = stringResource(R.string.empty_cloud_tip),
            style = MaterialTheme.typography.bodySmall.copy(color = RollMediumGray),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        TextButton(
            onClick = onSyncClick,
            modifier = Modifier.heightIn(min = 48.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudSync,
                contentDescription = null,
                tint = RollTurquoiseDeep,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = stringResource(R.string.sync_now),
                color = RollTurquoiseDeep,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
private fun CloudErrorState(
    message: String,
    onRetry: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 180.dp)
            .padding(horizontal = 24.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall.copy(color = RollWarningRed),
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(10.dp))
        TextButton(
            onClick = onRetry,
            modifier = Modifier
                .heightIn(min = 48.dp)
                .testTag("cloud_retry_button"),
        ) {
            Icon(
                imageVector = Icons.Rounded.Refresh,
                contentDescription = null,
                tint = RollGraphite,
                modifier = Modifier.size(16.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = stringResource(R.string.cloud_error_retry),
                color = RollGraphite,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Composable
internal fun LeaderboardFilterChip(
    label: String,
    swatch: Brush?,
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
        color = if (selected) RollTurquoise.copy(alpha = 0.14f) else RollWhite,
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) RollTurquoise else RollLightGray,
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            if (swatch != null) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(swatch),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (selected) RollTurquoiseDeep else RollGraphite,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}
