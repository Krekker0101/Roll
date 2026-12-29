package com.example.roll.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.roll.core.BallSkin
import com.example.roll.core.BallTexture
import com.example.roll.core.BallTrail
import com.example.ui.theme.RollBlue
import com.example.ui.theme.RollGraphite
import com.example.ui.theme.RollGraphiteDark
import com.example.ui.theme.RollLightGray
import com.example.ui.theme.RollMediumGray
import com.example.ui.theme.RollSurfacePure
import com.example.ui.theme.RollTurquoise
import com.example.ui.theme.RollTurquoiseDeep
import com.example.ui.theme.RollWarningOrange
import com.example.ui.theme.RollWhite
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private enum class CustomizationTab {
    MATERIALS,
    TEXTURES,
    TRAILS,
}

@Composable
fun CustomizationSheet(
    scorePoints: Int,
    unlockedBalls: Set<String>,
    selectedBallId: String,
    unlockedTextures: Set<String>,
    selectedTextureId: String,
    unlockedTrails: Set<String>,
    selectedTrailId: String,
    onSelectOrUnlockBall: (BallSkin) -> Unit,
    onSelectOrUnlockTexture: (BallTexture) -> Unit,
    onSelectOrUnlockTrail: (BallTrail) -> Unit,
    onDismiss: () -> Unit,
) {
    var activeTab by remember { mutableStateOf(CustomizationTab.MATERIALS) }
    var previewBallId by remember(selectedBallId) { mutableStateOf(selectedBallId) }
    var previewTextureId by remember(selectedTextureId) { mutableStateOf(selectedTextureId) }
    var previewTrailId by remember(selectedTrailId) { mutableStateOf(selectedTrailId) }

    val previewBall = remember(previewBallId) { BallSkin.byId(previewBallId) }
    val previewTexture = remember(previewTextureId) { BallTexture.byId(previewTextureId) }
    val previewTrail = remember(previewTrailId) { BallTrail.byId(previewTrailId) }

    val previewLockedInfo: Triple<Boolean, Int, () -> Unit> = when (activeTab) {
        CustomizationTab.MATERIALS -> {
            val unlocked = unlockedBalls.contains(previewBall.id) || previewBall.scoreCost == 0
            Triple(!unlocked, previewBall.scoreCost) { onSelectOrUnlockBall(previewBall) }
        }
        CustomizationTab.TEXTURES -> {
            val unlocked = unlockedTextures.contains(previewTexture.id) || previewTexture.scoreCost == 0
            Triple(!unlocked, previewTexture.scoreCost) { onSelectOrUnlockTexture(previewTexture) }
        }
        CustomizationTab.TRAILS -> {
            val unlocked = unlockedTrails.contains(previewTrail.id) || previewTrail.scoreCost == 0
            Triple(!unlocked, previewTrail.scoreCost) { onSelectOrUnlockTrail(previewTrail) }
        }
    }

    val stageBrush = remember {
        Brush.linearGradient(listOf(RollGraphite, RollGraphiteDark))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(RollGraphite.copy(alpha = 0.44f))
            .clickable(onClick = onDismiss)
            .testTag("customization_sheet"),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp)
                .fillMaxHeight(0.88f)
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
                Spacer(modifier = Modifier.height(12.dp))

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
                                .background(RollTurquoise.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = RollTurquoiseDeep,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                        Column {
                            Text(
                                text = stringResource(R.string.customize),
                                style = MaterialTheme.typography.titleLarge.copy(
                                    color = RollGraphite,
                                    letterSpacing = 2.sp,
                                    fontSize = 18.sp,
                                ),
                            )
                            Text(
                                text = stringResource(R.string.customize_subtitle),
                                style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = RollWarningOrange.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, RollWarningOrange.copy(alpha = 0.35f)),
                        ) {
                            Row(
                                modifier = Modifier
                                    .padding(horizontal = 11.dp, vertical = 6.dp)
                                    .testTag("score_points_balance"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Star,
                                    contentDescription = null,
                                    tint = RollWarningOrange,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.points_fmt, scorePoints),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = RollGraphite,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_collection_button"),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.close_button_desc),
                                tint = RollGraphite,
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Live Hero Stage Preview (Material + Texture + Animated Glowing Trail)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(138.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(stageBrush),
                ) {
                    LiveBallStagePreview(
                        skin = previewBall,
                        texture = previewTexture,
                        trail = previewTrail,
                        modifier = Modifier.fillMaxSize(),
                    )

                    // Top-left combo chip
                    Surface(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(12.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.28f),
                    ) {
                        val badgeLabel = if (previewLockedInfo.first) {
                            stringResource(R.string.previewing)
                        } else {
                            stringResource(R.string.equipped_combo_label)
                        }
                        Text(
                            text = badgeLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (previewLockedInfo.first) RollWarningOrange else RollTurquoise,
                                fontSize = 9.sp,
                                letterSpacing = 1.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        )
                    }

                    // Bottom combo caption
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${previewBall.name} · ${previewTexture.name} · ${previewTrail.name}",
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = RollWhite.copy(alpha = 0.90f),
                                fontWeight = FontWeight.SemiBold,
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Inline unlock CTA when previewing a locked item
                if (previewLockedInfo.first) {
                    val cost = previewLockedInfo.second
                    val canAfford = scorePoints >= cost
                    Spacer(modifier = Modifier.height(10.dp))
                    Button(
                        onClick = previewLockedInfo.third,
                        enabled = canAfford,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("unlock_preview_button"),
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RollWarningOrange,
                            contentColor = RollSurfacePure,
                            disabledContainerColor = RollLightGray,
                            disabledContentColor = RollMediumGray,
                        ),
                    ) {
                        Icon(
                            imageVector = if (canAfford) Icons.Rounded.Star else Icons.Rounded.Lock,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (canAfford) {
                                stringResource(R.string.unlock_points_fmt, cost)
                            } else {
                                stringResource(R.string.need_points_fmt, cost - scorePoints)
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                fontSize = 13.sp,
                                letterSpacing = 1.2.sp,
                            ),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // 3-Tab Switcher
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
                        CustomTabPill(
                            title = stringResource(R.string.tab_materials),
                            selected = activeTab == CustomizationTab.MATERIALS,
                            onClick = { activeTab = CustomizationTab.MATERIALS },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_tab_materials"),
                        )
                        CustomTabPill(
                            title = stringResource(R.string.tab_textures),
                            selected = activeTab == CustomizationTab.TEXTURES,
                            onClick = { activeTab = CustomizationTab.TEXTURES },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_tab_textures"),
                        )
                        CustomTabPill(
                            title = stringResource(R.string.tab_trails),
                            selected = activeTab == CustomizationTab.TRAILS,
                            onClick = { activeTab = CustomizationTab.TRAILS },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("custom_tab_trails"),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = { fadeIn(tween(170)) togetherWith fadeOut(tween(130)) },
                    label = "customizationTabContent",
                    modifier = Modifier.weight(1f),
                ) { tab ->
                    when (tab) {
                        CustomizationTab.MATERIALS -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(BallSkin.ALL, key = { it.id }) { skin ->
                                    val isUnlocked = unlockedBalls.contains(skin.id) || skin.scoreCost == 0
                                    val isEquipped = selectedBallId == skin.id
                                    val isPreviewing = previewBallId == skin.id && !isEquipped
                                    val canAfford = scorePoints >= skin.scoreCost
                                    CustomizationGridCard(
                                        title = skin.name,
                                        subtitle = skin.subtitle,
                                        isUnlocked = isUnlocked,
                                        isEquipped = isEquipped,
                                        isPreviewing = isPreviewing,
                                        canAfford = canAfford,
                                        cost = skin.scoreCost,
                                        testTag = "ball_card_${skin.id}",
                                        onClick = {
                                            previewBallId = skin.id
                                            if (isUnlocked) {
                                                onSelectOrUnlockBall(skin)
                                            }
                                        },
                                        preview = {
                                            SphereSwatchCanvas(
                                                skin = skin,
                                                texture = previewTexture,
                                                modifier = Modifier.size(54.dp),
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        CustomizationTab.TEXTURES -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(BallTexture.ALL, key = { it.id }) { tex ->
                                    val isUnlocked = unlockedTextures.contains(tex.id) || tex.scoreCost == 0
                                    val isEquipped = selectedTextureId == tex.id
                                    val isPreviewing = previewTextureId == tex.id && !isEquipped
                                    val canAfford = scorePoints >= tex.scoreCost
                                    CustomizationGridCard(
                                        title = tex.name,
                                        subtitle = tex.subtitle,
                                        isUnlocked = isUnlocked,
                                        isEquipped = isEquipped,
                                        isPreviewing = isPreviewing,
                                        canAfford = canAfford,
                                        cost = tex.scoreCost,
                                        testTag = "texture_card_${tex.id}",
                                        onClick = {
                                            previewTextureId = tex.id
                                            if (isUnlocked) {
                                                onSelectOrUnlockTexture(tex)
                                            }
                                        },
                                        preview = {
                                            SphereSwatchCanvas(
                                                skin = previewBall,
                                                texture = tex,
                                                modifier = Modifier.size(54.dp),
                                            )
                                        },
                                    )
                                }
                            }
                        }

                        CustomizationTab.TRAILS -> {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(2),
                                contentPadding = PaddingValues(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.fillMaxSize(),
                            ) {
                                items(BallTrail.ALL, key = { it.id }) { trail ->
                                    val isUnlocked = unlockedTrails.contains(trail.id) || trail.scoreCost == 0
                                    val isEquipped = selectedTrailId == trail.id
                                    val isPreviewing = previewTrailId == trail.id && !isEquipped
                                    val canAfford = scorePoints >= trail.scoreCost
                                    CustomizationGridCard(
                                        title = trail.name,
                                        subtitle = trail.subtitle,
                                        isUnlocked = isUnlocked,
                                        isEquipped = isEquipped,
                                        isPreviewing = isPreviewing,
                                        canAfford = canAfford,
                                        cost = trail.scoreCost,
                                        testTag = "trail_card_${trail.id}",
                                        onClick = {
                                            previewTrailId = trail.id
                                            if (isUnlocked) {
                                                onSelectOrUnlockTrail(trail)
                                            }
                                        },
                                        preview = {
                                            TrailMiniPreview(
                                                trail = trail,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(44.dp),
                                            )
                                        },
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

@Composable
private fun CustomTabPill(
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
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (selected) RollWhite else RollMediumGray,
                    letterSpacing = 0.8.sp,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                maxLines = 1,
            )
        }
    }
}

@Composable
private fun CustomizationGridCard(
    title: String,
    subtitle: String,
    isUnlocked: Boolean,
    isEquipped: Boolean,
    isPreviewing: Boolean,
    canAfford: Boolean,
    cost: Int,
    testTag: String,
    onClick: () -> Unit,
    preview: @Composable () -> Unit,
) {
    val borderColor = when {
        isEquipped -> RollTurquoise
        isPreviewing -> RollWarningOrange
        else -> RollLightGray
    }
    val bgColor = when {
        isEquipped -> RollTurquoise.copy(alpha = 0.10f)
        isPreviewing -> RollWarningOrange.copy(alpha = 0.08f)
        else -> RollWhite
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
        shape = RoundedCornerShape(20.dp),
        color = bgColor,
        border = BorderStroke(
            width = if (isEquipped || isPreviewing) 1.8.dp else 1.dp,
            color = borderColor,
        ),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            preview()

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        color = RollGraphite,
                        fontWeight = FontWeight.Bold,
                    ),
                    maxLines = 1,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = RollMediumGray,
                        fontSize = 10.sp,
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            when {
                isEquipped -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(Icons.Rounded.Check, contentDescription = null, tint = RollTurquoiseDeep, modifier = Modifier.size(14.dp))
                        Text(
                            text = stringResource(R.string.equipped),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = RollTurquoiseDeep,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                }
                isUnlocked -> {
                    Text(
                        text = stringResource(R.string.equip),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RollMediumGray,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
                else -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Icon(
                            imageVector = if (canAfford) Icons.Rounded.Star else Icons.Rounded.Lock,
                            contentDescription = null,
                            tint = if (canAfford) RollWarningOrange else RollMediumGray,
                            modifier = Modifier.size(13.dp),
                        )
                        Text(
                            text = stringResource(R.string.points_fmt, cost),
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

@Composable
private fun LiveBallStagePreview(
    skin: BallSkin,
    texture: BallTexture,
    trail: BallTrail,
    modifier: Modifier = Modifier,
) {
    val infinite = rememberInfiniteTransition(label = "previewStage")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "trailPhase",
    )

    val p1 = linearToSrgbColor(trail.primaryColor)
    val p2 = linearToSrgbColor(trail.secondaryColor)

    Canvas(modifier = modifier) {
        val cx = size.width * 0.64f
        val cy = size.height * 0.46f
        val r = (size.height * 0.28f).coerceAtMost(40f)

        // Subtle studio track ribbon line
        drawLine(
            color = Color.White.copy(alpha = 0.08f),
            start = Offset(0f, cy + r + 4f),
            end = Offset(size.width, cy + r + 4f),
            strokeWidth = 2f,
        )

        // Glowing trail orbs streaming behind ball
        val orbCount = if (trail.isAdditive) 14 else 7
        for (i in 0 until orbCount) {
            val t = ((i.toFloat() / orbCount) + phase) % 1f
            val ox = cx - r * 0.3f - t * (size.width * 0.56f)
            val wobble = sin((t * 8f + phase * 2f) * PI.toFloat()) * (if (trail.isAdditive) 10f else 3f) * trail.driftSpread * 2.5f
            val oy = cy + r * 0.45f + wobble - t * 6f
            val col = if (i % 2 == 0) p1 else p2
            val fade = (1f - t) * (1f - t * 0.35f)
            val orbR = (10f + (1f - t) * 18f) * trail.sizeScale
            if (trail.isAdditive) {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color.White.copy(alpha = 0.55f * fade),
                            col.copy(alpha = 0.68f * fade),
                            col.copy(alpha = 0f),
                        ),
                        center = Offset(ox, oy),
                        radius = orbR,
                    ),
                    radius = orbR,
                    center = Offset(ox, oy),
                )
            } else {
                drawCircle(
                    color = col.copy(alpha = 0.28f * fade),
                    radius = orbR * 0.65f,
                    center = Offset(ox, oy),
                )
            }
        }

        // Ground contact shadow
        drawOval(
            color = Color.Black.copy(alpha = 0.42f),
            topLeft = Offset(cx - r * 0.85f, cy + r * 0.88f),
            size = Size(r * 1.7f, r * 0.28f),
        )

        // Ambient glow rim behind ball when glowing trail active
        if (trail.isAdditive) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(p1.copy(alpha = 0.30f), Color.Transparent),
                    center = Offset(cx, cy),
                    radius = r * 1.85f,
                ),
                radius = r * 1.85f,
                center = Offset(cx, cy),
            )
        }

        drawStyledSphere(
            center = Offset(cx, cy),
            radius = r,
            skin = skin,
            texture = texture,
            rotationOffset = phase * r * 0.45f,
        )
    }
}

@Composable
private fun TrailMiniPreview(
    trail: BallTrail,
    modifier: Modifier = Modifier,
) {
    val p1 = linearToSrgbColor(trail.primaryColor)
    val p2 = linearToSrgbColor(trail.secondaryColor)
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                Brush.horizontalGradient(listOf(RollGraphiteDark, RollGraphite)),
            ),
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cy = size.height * 0.54f
            val startX = size.width * 0.14f
            val endX = size.width * 0.82f
            val span = endX - startX
            val count = if (trail.isAdditive) 10 else 6

            // Soft streak core
            drawLine(
                brush = Brush.horizontalGradient(
                    colors = listOf(Color.Transparent, p2.copy(alpha = if (trail.isAdditive) 0.55f else 0.25f), p1),
                    startX = startX,
                    endX = endX,
                ),
                start = Offset(startX, cy),
                end = Offset(endX, cy),
                strokeWidth = if (trail.isAdditive) 7f else 4f,
                cap = StrokeCap.Round,
            )

            for (i in 0 until count) {
                val t = i.toFloat() / (count - 1).coerceAtLeast(1)
                val x = startX + t * span
                val y = cy + sin(t * 5.2f) * (if (trail.isAdditive) 5f else 1.5f)
                val col = if (i % 2 == 0) p1 else p2
                val r = (4f + t * 10f) * (trail.sizeScale * 0.72f)
                if (trail.isAdditive) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = 0.65f * t),
                                col.copy(alpha = 0.72f * t),
                                Color.Transparent,
                            ),
                            center = Offset(x, y),
                            radius = r * 1.4f,
                        ),
                        radius = r * 1.4f,
                        center = Offset(x, y),
                    )
                } else {
                    drawCircle(
                        color = col.copy(alpha = 0.45f * t),
                        radius = r * 0.7f,
                        center = Offset(x, y),
                    )
                }
            }
            // Mini ball head
            drawCircle(
                color = RollWhite,
                radius = 7f,
                center = Offset(endX, cy),
            )
        }
    }
}

@Composable
private fun SphereSwatchCanvas(
    skin: BallSkin,
    texture: BallTexture,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val r = size.minDimension * 0.44f
        val center = Offset(size.width * 0.5f, size.height * 0.46f)
        drawOval(
            color = Color(0xFF343B44).copy(alpha = 0.16f),
            topLeft = Offset(center.x - r * 0.72f, center.y + r * 0.85f),
            size = Size(r * 1.44f, r * 0.28f),
        )
        drawStyledSphere(
            center = center,
            radius = r,
            skin = skin,
            texture = texture,
            rotationOffset = 0f,
        )
    }
}

private fun DrawScope.drawStyledSphere(
    center: Offset,
    radius: Float,
    skin: BallSkin,
    texture: BallTexture,
    rotationOffset: Float,
) {
    val base = linearToSrgbColor(skin.primaryColor)
    val stripe = linearToSrgbColor(skin.stripeColor)

    val spherePath = Path().apply {
        addOval(Rect(center.x - radius, center.y - radius, center.x + radius, center.y + radius))
    }

    clipPath(spherePath) {
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    Color(
                        (base.red + 0.16f).coerceAtMost(1f),
                        (base.green + 0.16f).coerceAtMost(1f),
                        (base.blue + 0.16f).coerceAtMost(1f),
                    ),
                    base,
                    Color(base.red * 0.52f, base.green * 0.55f, base.blue * 0.60f),
                ),
                center = Offset(center.x - radius * 0.30f, center.y - radius * 0.32f),
                radius = radius * 1.48f,
            ),
            radius = radius,
            center = center,
        )

        when (texture.surfaceMode) {
            1 -> { // Classic equatorial band & caps
                drawRect(
                    color = stripe.copy(alpha = 0.92f),
                    topLeft = Offset(center.x - radius, center.y - radius * 0.16f),
                    size = Size(radius * 2f, radius * 0.32f),
                )
                drawRect(
                    color = stripe.copy(alpha = 0.85f),
                    topLeft = Offset(center.x - radius, center.y - radius),
                    size = Size(radius * 2f, radius * 0.18f),
                )
            }
            2 -> { // Dual meridian
                val shift = (rotationOffset % (radius * 0.8f)) - radius * 0.4f
                drawRect(
                    color = stripe.copy(alpha = 0.92f),
                    topLeft = Offset(center.x - radius * 0.14f + shift * 0.25f, center.y - radius),
                    size = Size(radius * 0.28f, radius * 2f),
                )
                drawRect(
                    color = stripe.copy(alpha = 0.45f),
                    topLeft = Offset(center.x - radius, center.y - radius * 0.08f),
                    size = Size(radius * 2f, radius * 0.16f),
                )
            }
            3 -> { // Orbital cross rings
                drawLine(
                    color = stripe.copy(alpha = 0.90f),
                    start = Offset(center.x - radius, center.y - radius * 0.6f),
                    end = Offset(center.x + radius, center.y + radius * 0.6f),
                    strokeWidth = radius * 0.22f,
                )
                drawLine(
                    color = stripe.copy(alpha = 0.72f),
                    start = Offset(center.x - radius, center.y + radius * 0.6f),
                    end = Offset(center.x + radius, center.y - radius * 0.6f),
                    strokeWidth = radius * 0.18f,
                )
            }
            11 -> { // Carbon woven twill
                val step = radius * 0.28f
                var k = -radius * 2f
                while (k < radius * 2f) {
                    drawLine(
                        color = Color.Black.copy(alpha = 0.26f),
                        start = Offset(center.x - radius + k, center.y - radius),
                        end = Offset(center.x + k, center.y + radius),
                        strokeWidth = step * 0.36f,
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.10f),
                        start = Offset(center.x + radius - k, center.y - radius),
                        end = Offset(center.x - k, center.y + radius),
                        strokeWidth = step * 0.28f,
                    )
                    k += step
                }
                drawRect(
                    color = stripe.copy(alpha = 0.92f),
                    topLeft = Offset(center.x - radius, center.y - radius * 0.07f),
                    size = Size(radius * 2f, radius * 0.14f),
                )
            }
            12 -> { // Geodesic facet lattice
                val rings = 3
                for (i in -rings..rings) {
                    val y = center.y + i * radius * 0.34f
                    drawLine(
                        color = stripe.copy(alpha = 0.80f),
                        start = Offset(center.x - radius, y),
                        end = Offset(center.x + radius, y),
                        strokeWidth = radius * 0.06f,
                    )
                }
                for (i in -2..2) {
                    val dx = i * radius * 0.52f
                    drawLine(
                        color = stripe.copy(alpha = 0.72f),
                        start = Offset(center.x - radius + dx, center.y - radius),
                        end = Offset(center.x + radius + dx, center.y + radius),
                        strokeWidth = radius * 0.055f,
                    )
                    drawLine(
                        color = stripe.copy(alpha = 0.72f),
                        start = Offset(center.x + radius + dx, center.y - radius),
                        end = Offset(center.x - radius + dx, center.y + radius),
                        strokeWidth = radius * 0.055f,
                    )
                }
            }
            13 -> { // Brushed machined rings
                val count = 7
                for (i in 0..count) {
                    val y = center.y - radius + (i.toFloat() / count) * radius * 2f
                    val isAccent = i == 2 || i == 5
                    drawLine(
                        color = if (isAccent) stripe.copy(alpha = 0.88f) else Color.White.copy(alpha = 0.14f),
                        start = Offset(center.x - radius, y),
                        end = Offset(center.x + radius, y),
                        strokeWidth = if (isAccent) radius * 0.12f else radius * 0.04f,
                    )
                }
            }
        }

        // Studio specular highlight
        drawOval(
            color = Color.White.copy(alpha = 0.58f),
            topLeft = Offset(center.x - radius * 0.52f, center.y - radius * 0.68f),
            size = Size(radius * 0.56f, radius * 0.30f),
        )
    }
}

private fun linearToSrgbColor(rgb: FloatArray): Color {
    fun srgb(v: Float): Float = Math.pow(v.coerceIn(0f, 1f).toDouble(), 1.0 / 2.2).toFloat()
    return Color(srgb(rgb[0]), srgb(rgb[1]), srgb(rgb[2]))
}
