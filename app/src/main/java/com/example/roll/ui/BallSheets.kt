package com.example.roll.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.roll.core.BallSkin
import com.example.roll.core.QualityProfile
import kotlin.math.roundToInt
import com.example.ui.theme.RollGraphite
import com.example.ui.theme.RollLightGray
import com.example.ui.theme.RollMediumGray
import com.example.ui.theme.RollSurfacePure
import com.example.ui.theme.RollTurquoise
import com.example.ui.theme.RollWhite

@Composable
fun BallCollectionSheet(
    totalCrystals: Int,
    unlockedBalls: Set<String>,
    selectedBallId: String,
    onSelectOrUnlock: (BallSkin) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RollGraphite.copy(alpha = 0.34f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = RollSurfacePure,
            shadowElevation = 22.dp,
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(horizontal = 24.dp, vertical = 22.dp),
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.balls),
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = RollGraphite,
                            letterSpacing = 2.4.sp,
                        ),
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = RollWhite,
                            border = BorderStroke(1.dp, RollLightGray),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(Icons.Rounded.Diamond, contentDescription = null, tint = RollTurquoise, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "$totalCrystals",
                                    style = MaterialTheme.typography.titleMedium.copy(color = RollGraphite, fontWeight = FontWeight.Bold),
                                )
                            }
                        }
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_collection_button")) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_button_desc), tint = RollGraphite)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.height(310.dp),
                ) {
                    items(BallSkin.ALL, key = { it.id }) { skin ->
                        val isUnlocked = unlockedBalls.contains(skin.id) || skin.cost == 0
                        val isSelected = selectedBallId == skin.id
                        val canAfford = totalCrystals >= skin.cost

                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(22.dp))
                                .clickable(enabled = isUnlocked || canAfford) {
                                    onSelectOrUnlock(skin)
                                }
                                .testTag("ball_card_${skin.id}"),
                            shape = RoundedCornerShape(22.dp),
                            color = if (isSelected) RollTurquoise.copy(alpha = 0.12f) else RollWhite,
                            border = BorderStroke(
                                width = if (isSelected) 2.dp else 1.dp,
                                color = if (isSelected) RollTurquoise else RollLightGray,
                            ),
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                BallPreviewSphere(skin = skin, modifier = Modifier.size(56.dp))

                                Text(
                                    text = skin.name,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        color = RollGraphite,
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )

                                when {
                                    isSelected -> {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, tint = RollTurquoise, modifier = Modifier.size(14.dp))
                                            Text(stringResource(R.string.equipped), style = MaterialTheme.typography.labelSmall.copy(color = RollTurquoise))
                                        }
                                    }
                                    isUnlocked -> {
                                        Text(stringResource(R.string.equip), style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray))
                                    }
                                    else -> {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                                            Icon(
                                                imageVector = if (canAfford) Icons.Rounded.Diamond else Icons.Rounded.Lock,
                                                contentDescription = null,
                                                tint = if (canAfford) RollTurquoise else RollMediumGray,
                                                modifier = Modifier.size(13.dp),
                                            )
                                            Text(
                                                text = "${skin.cost}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    color = if (canAfford) RollGraphite else RollMediumGray,
                                                    fontWeight = FontWeight.Bold,
                                                ),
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
}

@Composable
private fun BallPreviewSphere(skin: BallSkin, modifier: Modifier = Modifier) {
    fun linToSrgb(c: Float): Float = Math.pow(c.coerceIn(0f, 1f).toDouble(), 1.0 / 2.2).toFloat()
    val base = Color(linToSrgb(skin.primaryColor[0]), linToSrgb(skin.primaryColor[1]), linToSrgb(skin.primaryColor[2]))
    val stripe = Color(linToSrgb(skin.stripeColor[0]), linToSrgb(skin.stripeColor[1]), linToSrgb(skin.stripeColor[2]))

    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.46f
        val center = Offset(size.width * 0.5f, size.height * 0.46f)

        // Subtle soft drop shadow
        drawOval(
            color = Color(0xFF343B44).copy(alpha = 0.16f),
            topLeft = Offset(center.x - r * 0.72f, center.y + r * 0.85f),
            size = Size(r * 1.44f, r * 0.28f),
        )

        val spherePath = Path().apply {
            addOval(
                androidx.compose.ui.geometry.Rect(
                    center.x - r, center.y - r,
                    center.x + r, center.y + r,
                )
            )
        }
        clipPath(spherePath) {
            // Base radial sphere shading
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        base.copy(red = (base.red + 0.12f).coerceAtMost(1f), green = (base.green + 0.12f).coerceAtMost(1f), blue = (base.blue + 0.12f).coerceAtMost(1f)),
                        base,
                        Color(base.red * 0.62f, base.green * 0.64f, base.blue * 0.68f),
                    ),
                    center = Offset(center.x - r * 0.3f, center.y - r * 0.32f),
                    radius = r * 1.45f,
                ),
                radius = r,
                center = center,
            )
            // Pattern stripe preview
            when (skin.patternType) {
                0 -> {
                    drawRect(
                        color = stripe.copy(alpha = 0.92f),
                        topLeft = Offset(center.x - r, center.y - r * 0.16f),
                        size = Size(r * 2f, r * 0.32f),
                    )
                }
                1 -> {
                    drawRect(
                        color = stripe.copy(alpha = 0.92f),
                        topLeft = Offset(center.x - r * 0.14f, center.y - r),
                        size = Size(r * 0.28f, r * 2f),
                    )
                }
                else -> {
                    drawRect(
                        color = stripe.copy(alpha = 0.88f),
                        topLeft = Offset(center.x - r, center.y - r * 0.13f),
                        size = Size(r * 2f, r * 0.26f),
                    )
                    drawRect(
                        color = stripe.copy(alpha = 0.88f),
                        topLeft = Offset(center.x - r * 0.13f, center.y - r),
                        size = Size(r * 0.26f, r * 2f),
                    )
                }
            }
            // Studio specular highlight
            drawOval(
                color = Color.White.copy(alpha = 0.58f),
                topLeft = Offset(center.x - r * 0.52f, center.y - r * 0.68f),
                size = Size(r * 0.56f, r * 0.32f),
            )
        }
    }
}

@Composable
fun SettingsSheet(
    sfxEnabled: Boolean,
    sfxVolume: Float,
    musicEnabled: Boolean,
    musicVolume: Float,
    hapticsEnabled: Boolean,
    weatherEnabled: Boolean,
    sensitivity: Float,
    qualityProfile: QualityProfile,
    onSfxChange: (Boolean) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onSfxPreview: () -> Unit,
    onMusicChange: (Boolean) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onWeatherChange: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onQualityChange: (QualityProfile) -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RollGraphite.copy(alpha = 0.34f))
            .clickable(onClick = onDismiss),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp),
            color = RollSurfacePure,
            shadowElevation = 22.dp,
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 22.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.settings),
                        style = MaterialTheme.typography.titleLarge.copy(
                            color = RollGraphite,
                            letterSpacing = 2.4.sp,
                        ),
                    )
                    IconButton(onClick = onDismiss, modifier = Modifier.testTag("close_settings_button")) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.close_button_desc), tint = RollGraphite)
                    }
                }

                // Dedicated Audio Settings Panel with independent SFX & Ambient volume sliders
                AudioSettingsPanel(
                    sfxEnabled = sfxEnabled,
                    sfxVolume = sfxVolume,
                    musicEnabled = musicEnabled,
                    musicVolume = musicVolume,
                    onSfxChange = onSfxChange,
                    onSfxVolumeChange = onSfxVolumeChange,
                    onSfxPreview = onSfxPreview,
                    onMusicChange = onMusicChange,
                    onMusicVolumeChange = onMusicVolumeChange,
                )

                // Haptics Toggle
                SettingToggleRow(
                    icon = Icons.Rounded.Vibration,
                    label = "Haptic Feedback",
                    checked = hapticsEnabled,
                    onCheckedChange = onHapticsChange,
                    testTag = "haptics_toggle",
                )

                // Dynamic Weather Toggle
                SettingToggleRow(
                    icon = Icons.Rounded.Air,
                    label = stringResource(R.string.weather_effects),
                    checked = weatherEnabled,
                    onCheckedChange = onWeatherChange,
                    testTag = "weather_toggle",
                )

                // Sensitivity slider
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = RollWhite,
                    border = BorderStroke(1.dp, RollLightGray),
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Rounded.Tune, contentDescription = null, tint = RollGraphite, modifier = Modifier.size(18.dp))
                                Text(stringResource(R.string.sensitivity), style = MaterialTheme.typography.bodyMedium.copy(color = RollGraphite))
                            }
                            Text(
                                text = String.format(java.util.Locale.US, "%.1fx", sensitivity),
                                style = MaterialTheme.typography.labelMedium.copy(color = RollTurquoise),
                            )
                        }
                        Slider(
                            value = sensitivity,
                            onValueChange = onSensitivityChange,
                            valueRange = 0.6f..1.6f,
                            colors = SliderDefaults.colors(
                                thumbColor = RollTurquoise,
                                activeTrackColor = RollTurquoise,
                                inactiveTrackColor = RollLightGray,
                            ),
                            modifier = Modifier.testTag("sensitivity_slider"),
                        )
                    }
                }

                // Graphics Quality Selector
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.graphics_quality),
                        style = MaterialTheme.typography.labelMedium.copy(color = RollMediumGray),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        QualityProfile.entries.forEach { profile ->
                            val selected = qualityProfile == profile
                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clip(CircleShape)
                                    .clickable { onQualityChange(profile) }
                                    .testTag("quality_${profile.id}"),
                                shape = CircleShape,
                                color = if (selected) RollGraphite else RollWhite,
                                border = BorderStroke(1.dp, if (selected) RollGraphite else RollLightGray),
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = when (profile) {
                                            QualityProfile.HIGH -> stringResource(R.string.quality_high)
                                            QualityProfile.MEDIUM -> stringResource(R.string.quality_medium)
                                            QualityProfile.LOW -> stringResource(R.string.quality_low)
                                        },
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            color = if (selected) RollWhite else RollGraphite,
                                        ),
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
            }
        }
    }
}

@Composable
private fun AudioSettingsPanel(
    sfxEnabled: Boolean,
    sfxVolume: Float,
    musicEnabled: Boolean,
    musicVolume: Float,
    onSfxChange: (Boolean) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onSfxPreview: () -> Unit,
    onMusicChange: (Boolean) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
) {
    Surface(
        modifier = Modifier.testTag("audio_settings_panel"),
        shape = RoundedCornerShape(22.dp),
        color = RollWhite,
        border = BorderStroke(1.dp, RollLightGray),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.VolumeUp,
                    contentDescription = null,
                    tint = RollTurquoise,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = stringResource(R.string.audio_settings),
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = RollMediumGray,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.6.sp,
                    ),
                )
            }

            AudioChannelRow(
                activeIcon = Icons.Rounded.GraphicEq,
                mutedIcon = Icons.Rounded.VolumeOff,
                label = stringResource(R.string.sound_effects),
                enabled = sfxEnabled,
                volume = sfxVolume,
                onEnabledChange = onSfxChange,
                onVolumeChange = onSfxVolumeChange,
                onVolumeChangeFinished = onSfxPreview,
                toggleTag = "sfx_toggle",
                sliderTag = "sfx_volume_slider",
                percentTag = "sfx_volume_percent",
            )

            HorizontalDivider(color = RollLightGray.copy(alpha = 0.72f))

            AudioChannelRow(
                activeIcon = Icons.Rounded.MusicNote,
                mutedIcon = Icons.Rounded.MusicOff,
                label = stringResource(R.string.ambient_tracks),
                enabled = musicEnabled,
                volume = musicVolume,
                onEnabledChange = onMusicChange,
                onVolumeChange = onMusicVolumeChange,
                onVolumeChangeFinished = {},
                toggleTag = "music_toggle",
                sliderTag = "music_volume_slider",
                percentTag = "music_volume_percent",
            )
        }
    }
}

@Composable
private fun AudioChannelRow(
    activeIcon: androidx.compose.ui.graphics.vector.ImageVector,
    mutedIcon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean,
    volume: Float,
    onEnabledChange: (Boolean) -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeChangeFinished: () -> Unit,
    toggleTag: String,
    sliderTag: String,
    percentTag: String,
) {
    val clamped = volume.coerceIn(0f, 1f)
    val isAudible = enabled && clamped > 0.005f
    val pct = (clamped * 100f).roundToInt()

    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(
                    imageVector = if (isAudible) activeIcon else mutedIcon,
                    contentDescription = null,
                    tint = if (isAudible) RollGraphite else RollMediumGray,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        color = if (isAudible) RollGraphite else RollMediumGray,
                    ),
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = if (isAudible) {
                        stringResource(R.string.volume_percent_fmt, pct)
                    } else {
                        stringResource(R.string.muted_label)
                    },
                    style = MaterialTheme.typography.labelMedium.copy(
                        color = if (isAudible) RollTurquoise else RollMediumGray,
                        fontWeight = FontWeight.SemiBold,
                    ),
                    modifier = Modifier.testTag(percentTag),
                )
                Switch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                    modifier = Modifier.testTag(toggleTag),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = RollSurfacePure,
                        checkedTrackColor = RollTurquoise,
                        uncheckedThumbColor = RollSurfacePure,
                        uncheckedTrackColor = RollLightGray,
                        uncheckedBorderColor = Color.Transparent,
                    ),
                )
            }
        }
        Slider(
            value = if (enabled) clamped else 0f,
            onValueChange = onVolumeChange,
            onValueChangeFinished = onVolumeChangeFinished,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = if (isAudible) RollTurquoise else RollMediumGray,
                activeTrackColor = if (isAudible) RollTurquoise else RollMediumGray.copy(alpha = 0.5f),
                inactiveTrackColor = RollLightGray,
            ),
            modifier = Modifier
                .fillMaxWidth()
                .alpha(if (enabled) 1f else 0.65f)
                .testTag(sliderTag),
        )
    }
}

@Composable
private fun SettingToggleRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = RollWhite,
        border = BorderStroke(1.dp, RollLightGray),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Icon(icon, contentDescription = null, tint = RollGraphite, modifier = Modifier.size(20.dp))
                Text(label, style = MaterialTheme.typography.bodyLarge.copy(color = RollGraphite))
            }
            Switch(
                checked = checked,
                onCheckedChange = onCheckedChange,
                modifier = Modifier.testTag(testTag),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = RollSurfacePure,
                    checkedTrackColor = RollTurquoise,
                    uncheckedThumbColor = RollSurfacePure,
                    uncheckedTrackColor = RollLightGray,
                    uncheckedBorderColor = Color.Transparent,
                ),
            )
        }
    }
}
