package com.example.roll.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RemoveRoad
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.roll.core.DailyChallenge
import com.example.roll.core.TrackModifier
import com.example.roll.systems.SaveManager
import com.example.ui.theme.RollBlue
import com.example.ui.theme.RollGraphite
import com.example.ui.theme.RollGraphiteDark
import com.example.ui.theme.RollLightGray
import com.example.ui.theme.RollMediumGray
import com.example.ui.theme.RollSurfacePure
import com.example.ui.theme.RollTurquoise
import com.example.ui.theme.RollWarningOrange
import com.example.ui.theme.RollWhite
import java.util.Locale

@Composable
fun DailyChallengeSheet(
    challenge: DailyChallenge,
    progress: SaveManager.DailyProgress,
    onStartChallenge: () -> Unit,
    onDismiss: () -> Unit,
) {
    val heroBrush = remember {
        Brush.linearGradient(listOf(RollGraphite, RollGraphiteDark))
    }
    val locSwatch = remember(challenge.location) {
        fun srgb(v: Float): Float = Math.pow(v.coerceIn(0f, 1f).toDouble(), 1.0 / 2.2).toFloat()
        val loc = challenge.location
        val top = Color(srgb(loc.skyHorizon[0]), srgb(loc.skyHorizon[1]), srgb(loc.skyHorizon[2]))
        val track = Color(srgb(loc.trackBase[0]), srgb(loc.trackBase[1]), srgb(loc.trackBase[2]))
        Brush.verticalGradient(listOf(top, track))
    }
    val goalRatio = (progress.bestDistance.toFloat() / challenge.targetDistanceMeters.coerceAtLeast(1)).coerceIn(0f, 1f)
    val progressBrush = remember {
        Brush.horizontalGradient(listOf(RollBlue, RollTurquoise))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RollGraphite.copy(alpha = 0.44f))
            .clickable(onClick = onDismiss)
            .testTag("daily_challenge_sheet"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = RollSurfacePure,
            shadowElevation = 24.dp,
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 22.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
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

                // Header row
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
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = RollWarningOrange,
                                modifier = Modifier.size(19.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.daily_challenge),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = RollGraphite,
                                    letterSpacing = 1.8.sp,
                                    fontSize = 18.sp,
                                ),
                            )
                            Text(
                                text = "${challenge.dateLabel} · ${challenge.location.title}",
                                style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_daily_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.close_button_desc),
                            tint = RollGraphite,
                        )
                    }
                }

                // Dark Hero Card with multipliers & goal progress
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(24.dp))
                        .background(heroBrush)
                        .padding(18.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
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
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(locSwatch),
                                )
                                Column {
                                    Text(
                                        text = challenge.title,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            color = RollWhite,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                    Text(
                                        text = challenge.location.title,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = RollWhite.copy(alpha = 0.68f),
                                        ),
                                    )
                                }
                            }

                            if (progress.streak > 0) {
                                Surface(
                                    shape = CircleShape,
                                    color = RollWarningOrange.copy(alpha = 0.22f),
                                    border = BorderStroke(1.dp, RollWarningOrange.copy(alpha = 0.5f)),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.LocalFireDepartment,
                                            contentDescription = null,
                                            tint = RollWarningOrange,
                                            modifier = Modifier.size(14.dp),
                                        )
                                        Text(
                                            text = stringResource(R.string.daily_streak_fmt, progress.streak),
                                            style = MaterialTheme.typography.labelSmall.copy(
                                                color = RollWhite,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 10.sp,
                                            ),
                                        )
                                    }
                                }
                            }
                        }

                        // Multiplier pills
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Surface(
                                shape = CircleShape,
                                color = RollTurquoise.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, RollTurquoise.copy(alpha = 0.55f)),
                            ) {
                                Text(
                                    text = stringResource(R.string.score_multiplier_fmt, challenge.formattedMultiplier()),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = RollTurquoise,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 0.8.sp,
                                    ),
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                )
                            }
                            Surface(
                                shape = CircleShape,
                                color = RollBlue.copy(alpha = 0.22f),
                                border = BorderStroke(1.dp, RollBlue.copy(alpha = 0.48f)),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Diamond,
                                        contentDescription = null,
                                        tint = RollBlue,
                                        modifier = Modifier.size(14.dp),
                                    )
                                    Text(
                                        text = stringResource(R.string.crystal_multiplier_fmt, challenge.crystalMultiplier),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = RollWhite,
                                            fontWeight = FontWeight.Bold,
                                        ),
                                    )
                                }
                            }
                        }

                        // Daily target progress bar
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    if (progress.completed) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = RollTurquoise,
                                            modifier = Modifier.size(15.dp),
                                        )
                                    }
                                    Text(
                                        text = if (progress.completed) {
                                            stringResource(R.string.daily_completed)
                                        } else {
                                            stringResource(R.string.daily_goal_label)
                                        },
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = if (progress.completed) RollTurquoise else RollWhite.copy(alpha = 0.72f),
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.sp,
                                        ),
                                    )
                                }
                                Text(
                                    text = stringResource(
                                        R.string.daily_goal_fmt,
                                        progress.bestDistance.coerceAtMost(challenge.targetDistanceMeters),
                                        challenge.targetDistanceMeters,
                                    ),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = RollWhite,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape)
                                    .background(RollWhite.copy(alpha = 0.14f)),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(goalRatio.coerceAtLeast(0.02f))
                                        .height(8.dp)
                                        .clip(CircleShape)
                                        .background(progressBrush),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = "${stringResource(R.string.daily_bonus_label)}: ${
                                        stringResource(R.string.daily_bonus_fmt, challenge.bonusPoints, challenge.bonusCrystals)
                                    }",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = RollWarningOrange.copy(alpha = 0.94f),
                                        fontSize = 10.sp,
                                    ),
                                )
                                if (progress.bestScore > 0) {
                                    Text(
                                        text = "${stringResource(R.string.daily_best_label)}: ${progress.bestScore}",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            color = RollWhite.copy(alpha = 0.78f),
                                            fontSize = 10.sp,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                // Active modifiers section
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.track_modifiers),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RollMediumGray,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp,
                        ),
                    )
                    challenge.modifiers.forEach { mod ->
                        ModifierRowCard(modifier = mod)
                    }
                }

                Spacer(modifier = Modifier.height(2.dp))

                // Primary CTA
                Button(
                    onClick = onStartChallenge,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("start_daily_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RollTurquoise,
                        contentColor = RollSurfacePure,
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 8.dp,
                        pressedElevation = 2.dp,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (progress.completed) {
                            stringResource(R.string.retry_challenge)
                        } else {
                            stringResource(R.string.play_challenge)
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 15.sp,
                            letterSpacing = 1.8.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ModifierRowCard(modifier: TrackModifier) {
    val (icon, tint) = modifierVisuals(modifier)
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = RollWhite,
        border = BorderStroke(1.dp, RollLightGray),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(tint.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = modifier.title,
                        style = MaterialTheme.typography.bodyMedium.copy(
                            color = RollGraphite,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = modifier.description,
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RollMediumGray,
                        ),
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            Surface(
                shape = CircleShape,
                color = tint.copy(alpha = 0.12f),
            ) {
                Text(
                    text = String.format(Locale.US, "+%.1f×", modifier.bonusAdd),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = tint,
                        fontWeight = FontWeight.Bold,
                    ),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                )
            }
        }
    }
}

private fun modifierVisuals(mod: TrackModifier): Pair<ImageVector, Color> = when (mod) {
    TrackModifier.HYPER_PACE -> Icons.Rounded.Bolt to RollWarningOrange
    TrackModifier.NO_CURBS -> Icons.Rounded.RemoveRoad to Color(0xFFE85B55)
    TrackModifier.NARROW_RIDGE -> Icons.Rounded.Compress to RollBlue
    TrackModifier.CROSSWIND -> Icons.Rounded.Air to RollTurquoise
    TrackModifier.HAZARD_SURGE -> Icons.Rounded.Warning to RollWarningOrange
    TrackModifier.SLICK_ROAD -> Icons.Rounded.Waves to RollBlue
}
