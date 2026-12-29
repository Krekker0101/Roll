package com.example.roll.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AcUnit
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Leaderboard
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.roll.ads.REWARDED_COINS_AMOUNT
import com.example.roll.ads.rememberInterstitialTransition
import com.example.roll.ads.rememberRewardedAdController
import kotlinx.coroutines.delay
import com.example.roll.core.BallSkin
import com.example.roll.core.BallTexture
import com.example.roll.core.BallTrail
import com.example.roll.core.DailyChallenge
import com.example.roll.core.FloatingScorePopup
import com.example.roll.core.GameLocation
import com.example.roll.core.GameState
import com.example.roll.core.NearMissTier
import com.example.roll.core.QualityProfile
import com.example.roll.core.UiSnapshot
import com.example.roll.render.WeatherType
import com.example.roll.systems.SaveManager
import java.util.Locale
import kotlin.math.roundToInt
import com.example.ui.theme.RollBlue
import com.example.ui.theme.RollGraphite
import com.example.ui.theme.RollLightGray
import com.example.ui.theme.RollMediumGray
import com.example.ui.theme.RollSurfacePure
import com.example.ui.theme.RollTurquoise
import com.example.ui.theme.RollWarningOrange
import com.example.ui.theme.RollWarningRed
import com.example.ui.theme.RollWhite

@Composable
fun GameUiOverlay(
    snapshot: UiSnapshot,
    selectedLocation: GameLocation,
    dailyChallenge: DailyChallenge,
    dailyProgress: SaveManager.DailyProgress,
    showDailySheet: Boolean,
    showCollectionSheet: Boolean,
    showSettingsSheet: Boolean,
    showLeaderboardSheet: Boolean,
    leaderboardState: LeaderboardUiState,
    lastRunRank: Int,
    unlockedBalls: Set<String>,
    selectedBallId: String,
    unlockedTextures: Set<String>,
    selectedTextureId: String,
    unlockedTrails: Set<String>,
    selectedTrailId: String,
    sfxEnabled: Boolean,
    sfxVolume: Float,
    musicEnabled: Boolean,
    musicVolume: Float,
    hapticsEnabled: Boolean,
    weatherEnabled: Boolean,
    sensitivity: Float,
    qualityProfile: QualityProfile,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onHome: () -> Unit,
    onRewardedCoins: () -> Unit,
    onOpenDaily: () -> Unit,
    onCloseDaily: () -> Unit,
    onStartDaily: () -> Unit,
    onOpenCollection: () -> Unit,
    onCloseCollection: () -> Unit,
    onOpenSettings: () -> Unit,
    onCloseSettings: () -> Unit,
    onOpenLeaderboard: (locationFilterId: String?, initialTab: LeaderboardTab) -> Unit,
    onCloseLeaderboard: () -> Unit,
    onSelectLeaderboardTab: (LeaderboardTab) -> Unit,
    onSelectLeaderboardMetric: (LeaderboardMetric) -> Unit,
    onSelectLeaderboardFilter: (String?) -> Unit,
    onClearScores: (String?) -> Unit,
    onSignInGoogle: () -> Unit,
    onSignOutGoogle: () -> Unit,
    onSyncCloud: () -> Unit,
    onRetryCloud: () -> Unit,
    onSelectLocation: (GameLocation) -> Unit,
    onSelectOrUnlockBall: (BallSkin) -> Unit,
    onSelectOrUnlockTexture: (BallTexture) -> Unit,
    onSelectOrUnlockTrail: (BallTrail) -> Unit,
    onSfxChange: (Boolean) -> Unit,
    onSfxVolumeChange: (Float) -> Unit,
    onSfxPreview: () -> Unit,
    onMusicChange: (Boolean) -> Unit,
    onMusicVolumeChange: (Float) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onWeatherChange: (Boolean) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onQualityChange: (QualityProfile) -> Unit,
) {
    val showInterstitialThen = rememberInterstitialTransition()
    val rewardedAdController = rememberRewardedAdController()
    var rewardBannerCounter by remember { mutableIntStateOf(0) }
    var showRewardBanner by remember { mutableStateOf(false) }

    LaunchedEffect(rewardBannerCounter) {
        if (rewardBannerCounter == 0) return@LaunchedEffect
        showRewardBanner = true
        delay(2600L)
        showRewardBanner = false
    }

    val triggerRewardedAd: () -> Unit = {
        rewardedAdController.showAd {
            onRewardedCoins()
            rewardBannerCounter++
        }
    }

    BackHandler(
        enabled = showDailySheet || showCollectionSheet || showSettingsSheet || showLeaderboardSheet ||
            snapshot.gameState == GameState.PLAYING ||
            snapshot.gameState == GameState.READY ||
            snapshot.gameState == GameState.PAUSED,
    ) {
        when {
            showLeaderboardSheet -> onCloseLeaderboard()
            showDailySheet -> onCloseDaily()
            showCollectionSheet -> onCloseCollection()
            showSettingsSheet -> onCloseSettings()
            snapshot.gameState == GameState.PLAYING || snapshot.gameState == GameState.READY -> onPause()
            snapshot.gameState == GameState.PAUSED -> onResume()
        }
    }

    val isDarkSky = selectedLocation.isDarkUi
    val activeIsDarkSky = if (snapshot.isDailyChallenge && snapshot.gameState != GameState.MAIN_MENU) {
        GameLocation.fromId(snapshot.currentLocationId).isDarkUi
    } else {
        selectedLocation.isDarkUi
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // Subtle top/bottom vignette scrims solely for crisp UI readability without muddying the 3D scene
        AnimatedVisibility(
            visible = snapshot.gameState == GameState.MAIN_MENU &&
                !showDailySheet && !showCollectionSheet && !showSettingsSheet && !showLeaderboardSheet,
            enter = fadeIn(tween(260)),
            exit = fadeOut(tween(180)),
        ) {
            MainMenuOverlay(
                locationBestScore = snapshot.locationBestScore,
                totalCrystals = snapshot.totalCrystals,
                selectedLocation = selectedLocation,
                dailyChallenge = dailyChallenge,
                dailyProgress = dailyProgress,
                weatherEnabled = weatherEnabled,
                isDarkSky = isDarkSky,
                onSelectLocation = onSelectLocation,
                onToggleWeather = { onWeatherChange(!weatherEnabled) },
                onPlay = onPlay,
                rewardedAdReady = rewardedAdController.isReady,
                onWatchRewardedAd = triggerRewardedAd,
                onOpenDaily = onOpenDaily,
                onOpenLeaderboard = { onOpenLeaderboard(null, LeaderboardTab.RANKINGS) },
                onOpenCollection = onOpenCollection,
                onOpenSettings = onOpenSettings,
            )
        }

        AnimatedVisibility(
            visible = snapshot.gameState == GameState.READY,
            enter = fadeIn(tween(220)),
            exit = fadeOut(tween(160)),
        ) {
            ReadyOverlay(onPause = onPause, runCrystals = snapshot.runCrystals, isDarkSky = activeIsDarkSky)
        }

        AnimatedVisibility(
            visible = snapshot.gameState == GameState.PLAYING || snapshot.gameState == GameState.FALLING,
            enter = fadeIn(tween(180)),
            exit = fadeOut(tween(160)),
        ) {
            PlayingHud(
                distance = snapshot.distanceMeters,
                crystals = snapshot.runCrystals,
                speedNormalized = snapshot.speedNormalized,
                isNewPb = snapshot.isNewRecord || snapshot.isNewLocationRecord,
                showGestureHint = snapshot.showGestureHint,
                isDarkSky = activeIsDarkSky,
                isDailyChallenge = snapshot.isDailyChallenge,
                scoreMultiplier = snapshot.scoreMultiplier,
                dailyTargetMeters = snapshot.dailyTargetMeters,
                dailyTargetReached = snapshot.dailyTargetReached,
                comboCount = snapshot.comboCount,
                comboMultiplier = snapshot.comboMultiplier,
                comboTimerNormalized = snapshot.comboTimerNormalized,
                scorePopups = snapshot.scorePopups,
                onPause = onPause,
            )
        }

        AnimatedVisibility(
            visible = snapshot.gameState == GameState.PAUSED,
            enter = fadeIn(tween(180)) + scaleIn(tween(200), initialScale = 0.94f),
            exit = fadeOut(tween(140)) + scaleOut(tween(140), targetScale = 0.96f),
        ) {
            PauseOverlay(
                distance = snapshot.distanceMeters,
                onResume = onResume,
                onRestart = onRestart,
                onHome = onHome,
            )
        }

        AnimatedVisibility(
            visible = snapshot.gameState == GameState.GAME_OVER && !showLeaderboardSheet && !showDailySheet,
            enter = fadeIn(tween(240)) + scaleIn(tween(260), initialScale = 0.92f),
            exit = fadeOut(tween(150)),
        ) {
            val activeLocation = GameLocation.fromId(snapshot.currentLocationId)
            val totalAwardedCrystals = if (snapshot.isDailyChallenge) {
                snapshot.runCrystals * snapshot.crystalMultiplier + snapshot.dailyBonusAwardedCrystals
            } else {
                snapshot.runCrystals
            }
            GameOverOverlay(
                distance = snapshot.distanceMeters,
                locationBestScore = snapshot.locationBestScore,
                earnedCrystals = totalAwardedCrystals,
                isNewGlobalRecord = snapshot.isNewRecord,
                isNewLocationRecord = snapshot.isNewLocationRecord,
                locationTitle = activeLocation.title,
                lastRunRank = lastRunRank,
                isDailyChallenge = snapshot.isDailyChallenge,
                scoreMultiplier = snapshot.scoreMultiplier,
                effectiveScore = snapshot.effectiveScore,
                dailyBonusAwardedPoints = snapshot.dailyBonusAwardedPoints,
                dailyBonusAwardedCrystals = snapshot.dailyBonusAwardedCrystals,
                maxComboCount = snapshot.maxComboCount,
                comboBonusPoints = snapshot.comboBonusPoints,
                rewardedAdReady = rewardedAdController.isReady,
                onWatchRewardedAd = triggerRewardedAd,
                onRestart = { showInterstitialThen(onRestart) },
                onOpenLeaderboard = { onOpenLeaderboard(activeLocation.id, LeaderboardTab.RANKINGS) },
                onHome = { showInterstitialThen(onHome) },
            )
        }

        if (showDailySheet) {
            DailyChallengeSheet(
                challenge = dailyChallenge,
                progress = dailyProgress,
                onStartChallenge = onStartDaily,
                onDismiss = onCloseDaily,
            )
        }

        if (showCollectionSheet) {
            CustomizationSheet(
                scorePoints = snapshot.scorePoints,
                unlockedBalls = unlockedBalls,
                selectedBallId = selectedBallId,
                unlockedTextures = unlockedTextures,
                selectedTextureId = selectedTextureId,
                unlockedTrails = unlockedTrails,
                selectedTrailId = selectedTrailId,
                onSelectOrUnlockBall = onSelectOrUnlockBall,
                onSelectOrUnlockTexture = onSelectOrUnlockTexture,
                onSelectOrUnlockTrail = onSelectOrUnlockTrail,
                onDismiss = onCloseCollection,
            )
        }

        if (showSettingsSheet) {
            SettingsSheet(
                sfxEnabled = sfxEnabled,
                sfxVolume = sfxVolume,
                musicEnabled = musicEnabled,
                musicVolume = musicVolume,
                hapticsEnabled = hapticsEnabled,
                weatherEnabled = weatherEnabled,
                sensitivity = sensitivity,
                qualityProfile = qualityProfile,
                onSfxChange = onSfxChange,
                onSfxVolumeChange = onSfxVolumeChange,
                onSfxPreview = onSfxPreview,
                onMusicChange = onMusicChange,
                onMusicVolumeChange = onMusicVolumeChange,
                onHapticsChange = onHapticsChange,
                onWeatherChange = onWeatherChange,
                onSensitivityChange = onSensitivityChange,
                onQualityChange = onQualityChange,
                onDismiss = onCloseSettings,
            )
        }

        if (showLeaderboardSheet) {
            LeaderboardSheet(
                state = leaderboardState,
                activeLocation = selectedLocation,
                onSelectTab = onSelectLeaderboardTab,
                onSelectMetric = onSelectLeaderboardMetric,
                onSelectFilter = onSelectLeaderboardFilter,
                onSelectLocationToPlay = { loc ->
                    onSelectLocation(loc)
                    onCloseLeaderboard()
                },
                onClearScores = onClearScores,
                onSignInGoogle = onSignInGoogle,
                onSignOutGoogle = onSignOutGoogle,
                onSyncCloud = onSyncCloud,
                onRetryCloud = onRetryCloud,
                onDismiss = onCloseLeaderboard,
            )
        }

        AnimatedVisibility(
            visible = showRewardBanner,
            enter = fadeIn(tween(200)) + scaleIn(tween(220), initialScale = 0.9f),
            exit = fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 74.dp),
        ) {
            Surface(
                shape = CircleShape,
                color = RollTurquoise,
                shadowElevation = 10.dp,
                modifier = Modifier.testTag("reward_claimed_banner"),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Diamond,
                        contentDescription = null,
                        tint = RollWhite,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.reward_claimed_fmt, REWARDED_COINS_AMOUNT),
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = RollWhite,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun MainMenuOverlay(
    locationBestScore: Int,
    totalCrystals: Int,
    selectedLocation: GameLocation,
    dailyChallenge: DailyChallenge,
    dailyProgress: SaveManager.DailyProgress,
    weatherEnabled: Boolean,
    isDarkSky: Boolean,
    onSelectLocation: (GameLocation) -> Unit,
    onToggleWeather: () -> Unit,
    onPlay: () -> Unit,
    rewardedAdReady: Boolean,
    onWatchRewardedAd: () -> Unit,
    onOpenDaily: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenCollection: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val titleColor = if (isDarkSky) RollWhite else RollGraphite
    val accentLine = remember(selectedLocation) {
        Color(
            selectedLocation.trackLine[0].coerceIn(0f, 1f),
            selectedLocation.trackLine[1].coerceIn(0f, 1f),
            selectedLocation.trackLine[2].coerceIn(0f, 1f),
        )
    }
    val accentBrush = remember(accentLine) {
        Brush.horizontalGradient(listOf(accentLine, RollBlue))
    }
    val locationSwatches = remember {
        fun srgb(v: Float): Float = Math.pow(v.coerceIn(0f, 1f).toDouble(), 1.0 / 2.2).toFloat()
        GameLocation.entries.associateWith { loc ->
            val top = Color(srgb(loc.skyHorizon[0]), srgb(loc.skyHorizon[1]), srgb(loc.skyHorizon[2]))
            val track = Color(srgb(loc.trackBase[0]), srgb(loc.trackBase[1]), srgb(loc.trackBase[2]))
            Brush.verticalGradient(listOf(top, track))
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 18.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Top HUD stats (tapping BEST opens the local leaderboard)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 520.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MetricPill(
                    isDarkSky = isDarkSky,
                    icon = {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = stringResource(R.string.open_leaderboard_desc),
                            tint = RollWarningOrange,
                            modifier = Modifier.size(18.dp),
                        )
                    },
                    label = stringResource(R.string.best_score),
                    value = "${locationBestScore}m",
                    onClick = onOpenLeaderboard,
                    showChevron = true,
                    modifier = Modifier.testTag("leaderboard_button"),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val weatherType = WeatherType.forLocation(selectedLocation)
                    if (weatherType != WeatherType.NONE) {
                        val (wIcon, wLabel, wTint) = when {
                            !weatherEnabled -> Triple(Icons.Rounded.WbSunny, stringResource(R.string.weather_off_label), if (isDarkSky) RollWhite.copy(alpha = 0.6f) else RollMediumGray)
                            weatherType == WeatherType.DUST_STORM || weatherType == WeatherType.QUARRY_DUST -> Triple(Icons.Rounded.Air, stringResource(R.string.weather_dust_label), RollWarningOrange)
                            weatherType == WeatherType.RAIN || weatherType == WeatherType.DRIZZLE -> Triple(Icons.Rounded.WaterDrop, stringResource(R.string.weather_rain_label), RollBlue)
                            weatherType == WeatherType.SNOW_DRIFT -> Triple(Icons.Rounded.AcUnit, stringResource(R.string.weather_snow_label), RollTurquoise)
                            else -> Triple(Icons.Rounded.CloudQueue, stringResource(R.string.weather_mist_label), RollTurquoise)
                        }
                        Surface(
                            modifier = Modifier
                                .height(48.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onToggleWeather)
                                .testTag("quick_weather_toggle"),
                            shape = CircleShape,
                            color = if (isDarkSky) RollGraphite.copy(alpha = 0.62f) else RollSurfacePure.copy(alpha = 0.86f),
                            border = BorderStroke(
                                1.dp,
                                if (weatherEnabled) wTint.copy(alpha = 0.55f) else if (isDarkSky) Color.White.copy(alpha = 0.18f) else RollLightGray,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = wIcon,
                                    contentDescription = stringResource(R.string.weather_toggle_desc),
                                    tint = wTint,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = wLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (weatherEnabled) {
                                            if (isDarkSky) RollWhite else RollGraphite
                                        } else {
                                            if (isDarkSky) RollWhite.copy(alpha = 0.6f) else RollMediumGray
                                        },
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                )
                            }
                        }
                    }
                    MetricPill(
                        isDarkSky = isDarkSky,
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Diamond,
                                contentDescription = stringResource(R.string.crystal_icon_desc),
                                tint = RollTurquoise,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        label = null,
                        value = "$totalCrystals",
                    )
                }
            }

            val rewardDesc = stringResource(R.string.watch_ad_reward_desc, REWARDED_COINS_AMOUNT)
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterEnd) {
                Surface(
                    onClick = onWatchRewardedAd,
                    enabled = rewardedAdReady,
                    shape = CircleShape,
                    color = if (isDarkSky) RollGraphite.copy(alpha = 0.72f) else RollSurfacePure.copy(alpha = 0.90f),
                    border = BorderStroke(
                        1.dp,
                        if (rewardedAdReady) RollTurquoise.copy(alpha = 0.65f) else if (isDarkSky) Color.White.copy(alpha = 0.16f) else RollLightGray,
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .alpha(if (rewardedAdReady) 1f else 0.58f)
                        .semantics { contentDescription = rewardDesc }
                        .testTag("menu_rewarded_ad_button"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayCircle,
                            contentDescription = null,
                            tint = RollTurquoise,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = if (rewardedAdReady) {
                                stringResource(R.string.watch_ad_short_fmt, REWARDED_COINS_AMOUNT)
                            } else {
                                "…"
                            },
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (isDarkSky) RollWhite else RollGraphite,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                        Icon(
                            imageVector = Icons.Rounded.Diamond,
                            contentDescription = null,
                            tint = RollTurquoise,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
        }

        // Clean high-contrast wordmark above live rolling 3D scene
        Column(
            modifier = Modifier.offset(y = (-54).dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "ROLL",
                style = MaterialTheme.typography.displayLarge.copy(
                    color = titleColor,
                    letterSpacing = 12.sp,
                ),
            )
            Spacer(modifier = Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .width(48.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(accentBrush),
            )
        }

        // Bottom controls + Live Location Picker strip
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 460.dp)
                .padding(bottom = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Daily Challenge banner card
            DailyChallengeBanner(
                challenge = dailyChallenge,
                progress = dailyProgress,
                isDarkSky = isDarkSky,
                onClick = onOpenDaily,
            )

            // Instant live-preview location switcher
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                GameLocation.entries.forEach { loc ->
                    val selected = loc == selectedLocation
                    val swatchBrush = locationSwatches.getValue(loc)
                    Surface(
                        modifier = Modifier
                            .height(48.dp)
                            .clip(CircleShape)
                            .clickable { onSelectLocation(loc) }
                            .testTag("location_${loc.id}"),
                        shape = CircleShape,
                        color = if (selected) {
                            if (isDarkSky) RollWhite.copy(alpha = 0.94f) else RollGraphite
                        } else {
                            if (isDarkSky) RollGraphite.copy(alpha = 0.62f) else RollSurfacePure.copy(alpha = 0.80f)
                        },
                        border = BorderStroke(
                            width = if (selected) 1.5.dp else 1.dp,
                            color = if (selected) accentLine else Color.White.copy(alpha = 0.22f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            // Miniature biome color swatch dot
                            Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(swatchBrush),
                            )
                            Text(
                                text = loc.title,
                                style = MaterialTheme.typography.labelMedium.copy(
                                    color = if (selected) {
                                        if (isDarkSky) RollGraphite else RollWhite
                                    } else {
                                        if (isDarkSky) RollWhite else RollGraphite
                                    },
                                    letterSpacing = 0.6.sp,
                                ),
                            )
                        }
                    }
                }
            }

            // Primary PLAY button
            Button(
                onClick = onPlay,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(60.dp)
                    .testTag("play_button"),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (isDarkSky) RollWhite else RollGraphite,
                    contentColor = if (isDarkSky) RollGraphite else RollWhite,
                ),
                elevation = ButtonDefaults.buttonElevation(
                    defaultElevation = 10.dp,
                    pressedElevation = 2.dp,
                ),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(26.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.play),
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontSize = 16.sp,
                        letterSpacing = 2.8.sp,
                    ),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                SecondaryGlassButton(
                    isDarkSky = isDarkSky,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("collection_button"),
                    icon = Icons.Rounded.AutoAwesome,
                    label = stringResource(R.string.customize),
                    onClick = onOpenCollection,
                )
                SecondaryGlassButton(
                    isDarkSky = isDarkSky,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("settings_button"),
                    icon = Icons.Rounded.Settings,
                    label = stringResource(R.string.settings),
                    onClick = onOpenSettings,
                )
            }
        }
    }
}

@Composable
private fun ReadyOverlay(
    onPause: () -> Unit,
    runCrystals: Int,
    isDarkSky: Boolean,
) {
    val infinite = rememberInfiniteTransition(label = "readyPulse")
    val drift by infinite.animateFloat(
        initialValue = -22f,
        targetValue = 22f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "fingerDrift",
    )
    val pulse by infinite.animateFloat(
        initialValue = 0.78f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "textPulse",
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CompactCrystalChip(count = runCrystals, isDarkSky = isDarkSky)
            PauseCircleButton(onClick = onPause, isDarkSky = isDarkSky)
        }

        Surface(
            modifier = Modifier
                .padding(bottom = 64.dp)
                .alpha(pulse),
            shape = RoundedCornerShape(28.dp),
            color = if (isDarkSky) RollGraphite.copy(alpha = 0.78f) else RollSurfacePure.copy(alpha = 0.88f),
            border = BorderStroke(1.dp, if (isDarkSky) Color.White.copy(alpha = 0.22f) else RollLightGray),
            shadowElevation = 6.dp,
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 28.dp, vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(88.dp)
                        .height(34.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(if (isDarkSky) Color.White.copy(alpha = 0.25f) else RollLightGray),
                    )
                    Icon(
                        imageVector = Icons.Rounded.TouchApp,
                        contentDescription = null,
                        tint = RollTurquoise,
                        modifier = Modifier
                            .size(28.dp)
                            .offset(x = drift.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.tap_to_start),
                    style = MaterialTheme.typography.labelLarge.copy(
                        color = if (isDarkSky) RollWhite else RollGraphite,
                        letterSpacing = 2.4.sp,
                    ),
                )
            }
        }
    }
}

@Composable
private fun PlayingHud(
    distance: Int,
    crystals: Int,
    speedNormalized: Float,
    isNewPb: Boolean,
    showGestureHint: Boolean,
    isDarkSky: Boolean,
    isDailyChallenge: Boolean,
    scoreMultiplier: Float,
    dailyTargetMeters: Int,
    dailyTargetReached: Boolean,
    comboCount: Int,
    comboMultiplier: Float,
    comboTimerNormalized: Float,
    scorePopups: List<FloatingScorePopup>,
    onPause: () -> Unit,
) {
    val speedBarBrush = remember {
        Brush.horizontalGradient(listOf(RollBlue, RollTurquoise))
    }
    Box(modifier = Modifier.fillMaxSize()) {
        // Screen-space floating score popups anchored to exact OpenGL viewport coordinates
        if (scorePopups.isNotEmpty()) {
            FloatingScorePopupsLayer(
                popups = scorePopups,
                isDarkSky = isDarkSky,
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 14.dp),
        ) {
            CompactCrystalChip(
                count = crystals,
                isDarkSky = isDarkSky,
                modifier = Modifier.align(Alignment.TopStart),
            )

        Column(
            modifier = Modifier.align(Alignment.TopCenter),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "$distance",
                style = MaterialTheme.typography.displayMedium.copy(
                    color = if (isDarkSky) RollWhite else RollGraphite,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.testTag("hud_distance"),
            )
            Box(
                modifier = Modifier
                    .width(56.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(if (isDarkSky) Color.White.copy(alpha = 0.22f) else RollLightGray),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = speedNormalized.coerceIn(0.06f, 1f)
                        }
                        .clip(CircleShape)
                        .background(speedBarBrush),
                )
            }
            AnimatedVisibility(
                visible = comboCount > 0 && comboTimerNormalized > 0f,
                enter = fadeIn(tween(140)) + scaleIn(tween(180), initialScale = 0.72f),
                exit = fadeOut(tween(180)) + scaleOut(tween(160), targetScale = 0.8f),
            ) {
                ComboHudBadge(
                    comboCount = comboCount,
                    comboMultiplier = comboMultiplier,
                    timerNormalized = comboTimerNormalized,
                    isDarkSky = isDarkSky,
                )
            }
            if (isDailyChallenge) {
                Row(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("hud_daily_chips"),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val multText = String.format(Locale.US, "%.1f×", (scoreMultiplier * 10f).roundToInt() / 10f)
                    Surface(
                        shape = CircleShape,
                        color = RollWarningOrange.copy(alpha = 0.90f),
                    ) {
                        Text(
                            text = multText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = RollSurfacePure,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.6.sp,
                            ),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                    if (dailyTargetMeters > 0) {
                        Surface(
                            shape = CircleShape,
                            color = if (dailyTargetReached) {
                                RollTurquoise.copy(alpha = 0.92f)
                            } else if (isDarkSky) {
                                RollGraphite.copy(alpha = 0.68f)
                            } else {
                                RollSurfacePure.copy(alpha = 0.88f)
                            },
                            border = if (dailyTargetReached) null else BorderStroke(
                                1.dp,
                                if (isDarkSky) Color.White.copy(alpha = 0.22f) else RollLightGray,
                            ),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                if (dailyTargetReached) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = RollSurfacePure,
                                        modifier = Modifier.size(11.dp),
                                    )
                                }
                                Text(
                                    text = if (dailyTargetReached) {
                                        stringResource(R.string.daily_completed)
                                    } else {
                                        stringResource(R.string.daily_goal_fmt, distance, dailyTargetMeters)
                                    },
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = if (dailyTargetReached) {
                                            RollSurfacePure
                                        } else if (isDarkSky) {
                                            RollWhite
                                        } else {
                                            RollGraphite
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = isNewPb,
                enter = fadeIn(tween(200)) + scaleIn(tween(200)),
                exit = fadeOut(tween(150)),
            ) {
                Surface(
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .testTag("hud_new_pb_badge"),
                    shape = CircleShape,
                    color = RollTurquoise.copy(alpha = 0.90f),
                ) {
                    Text(
                        text = stringResource(R.string.new_pb_badge),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = RollSurfacePure,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            fontSize = 9.sp,
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
                    )
                }
            }
        }

        PauseCircleButton(
            onClick = onPause,
            isDarkSky = isDarkSky,
            modifier = Modifier.align(Alignment.TopEnd),
        )

        AnimatedVisibility(
            visible = showGestureHint,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 28.dp),
            enter = fadeIn(tween(200)),
            exit = fadeOut(tween(500)),
        ) {
            Surface(
                shape = CircleShape,
                color = if (isDarkSky) RollGraphite.copy(alpha = 0.72f) else RollSurfacePure.copy(alpha = 0.80f),
            ) {
                Text(
                    text = stringResource(R.string.hold_to_roll),
                    style = MaterialTheme.typography.bodyMedium.copy(color = if (isDarkSky) RollWhite else RollGraphite),
                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                )
            }
        }
        }
    }
}

@Composable
private fun ComboHudBadge(
    comboCount: Int,
    comboMultiplier: Float,
    timerNormalized: Float,
    isDarkSky: Boolean,
) {
    val accentColor = when {
        comboMultiplier >= 5.0f -> RollWarningRed
        comboMultiplier >= 3.5f -> RollWarningOrange
        comboMultiplier >= 2.0f -> RollBlue
        else -> RollTurquoise
    }
    val multText = String.format(Locale.US, "%.1f", (comboMultiplier * 10f).roundToInt() / 10f)
    val bump = remember { Animatable(1f) }
    LaunchedEffect(comboCount) {
        if (comboCount > 0) {
            bump.snapTo(1.22f)
            bump.animateTo(1f, animationSpec = tween(220, easing = FastOutSlowInEasing))
        }
    }

    Surface(
        modifier = Modifier
            .padding(top = 8.dp)
            .graphicsLayer {
                scaleX = bump.value
                scaleY = bump.value
            }
            .testTag("hud_combo_badge"),
        shape = RoundedCornerShape(14.dp),
        color = if (isDarkSky) RollGraphite.copy(alpha = 0.82f) else RollSurfacePure.copy(alpha = 0.94f),
        border = BorderStroke(1.25.dp, accentColor.copy(alpha = 0.78f)),
        shadowElevation = 6.dp,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (comboMultiplier >= 3.5f) Icons.Rounded.LocalFireDepartment else Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(13.dp),
                )
                Text(
                    text = stringResource(R.string.combo_fmt, multText),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (isDarkSky) RollWhite else RollGraphite,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 11.sp,
                        letterSpacing = 0.8.sp,
                    ),
                )
            }
            Box(
                modifier = Modifier
                    .width(74.dp)
                    .height(3.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.22f)),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .graphicsLayer {
                            transformOrigin = TransformOrigin(0f, 0.5f)
                            scaleX = timerNormalized.coerceIn(0f, 1f)
                        }
                        .clip(CircleShape)
                        .background(accentColor),
                )
            }
        }
    }
}

@Composable
private fun FloatingScorePopupsLayer(
    popups: List<FloatingScorePopup>,
    isDarkSky: Boolean,
) {
    val density = LocalDensity.current
    val floatDistancePx = remember(density) { with(density) { 74.dp.toPx() } }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }

        popups.forEach { popup ->
            key(popup.id) {
                val durationMs = when (popup.tier) {
                    NearMissTier.INSANE -> 1100
                    NearMissTier.RAZOR -> 980
                    NearMissTier.TIGHT -> 880
                }
                val anim = remember { Animatable(0f) }
                LaunchedEffect(popup.id) {
                    anim.animateTo(
                        targetValue = 1f,
                        animationSpec = tween(durationMs, easing = LinearEasing),
                    )
                }

                val accent = when (popup.tier) {
                    NearMissTier.INSANE -> RollWarningOrange
                    NearMissTier.RAZOR -> RollBlue
                    NearMissTier.TIGHT -> RollTurquoise
                }
                val tierLabel = when (popup.tier) {
                    NearMissTier.INSANE -> stringResource(R.string.dodge_insane)
                    NearMissTier.RAZOR -> stringResource(R.string.dodge_razor)
                    NearMissTier.TIGHT -> stringResource(R.string.dodge_tight)
                }
                val multText = String.format(Locale.US, "%.1f×", (popup.multiplier * 10f).roundToInt() / 10f)
                val anchorX = (popup.screenX * widthPx).roundToInt()
                val anchorY = (popup.screenY * heightPx).roundToInt()

                Surface(
                    modifier = Modifier
                        .offset { IntOffset(anchorX, anchorY) }
                        .graphicsLayer {
                            val t = anim.value
                            // Smooth ease-out rise with punchy overshoot scale-in and clean late fade
                            val rise = 1f - (1f - t) * (1f - t)
                            val popScale = when {
                                t < 0.14f -> 0.58f + (t / 0.14f) * 0.58f
                                t < 0.28f -> 1.16f - ((t - 0.14f) / 0.14f) * 0.16f
                                else -> 1.0f
                            }
                            val fade = when {
                                t < 0.10f -> t / 0.10f
                                t > 0.62f -> (1f - (t - 0.62f) / 0.38f).coerceIn(0f, 1f)
                                else -> 1f
                            }
                            translationX = -size.width * 0.5f
                            translationY = -size.height * 0.5f - rise * floatDistancePx
                            scaleX = popScale
                            scaleY = popScale
                            alpha = fade
                        }
                        .testTag("floating_score_popup"),
                    shape = CircleShape,
                    color = if (isDarkSky) RollGraphite.copy(alpha = 0.88f) else RollSurfacePure.copy(alpha = 0.96f),
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.85f)),
                    shadowElevation = 8.dp,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                    ) {
                        Text(
                            text = "+${popup.points}",
                            style = MaterialTheme.typography.titleSmall.copy(
                                color = accent,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 14.sp,
                                letterSpacing = 0.4.sp,
                            ),
                        )
                        Text(
                            text = tierLabel,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isDarkSky) RollWhite else RollGraphite,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                letterSpacing = 0.8.sp,
                            ),
                        )
                        if (popup.comboCount >= 2) {
                            Text(
                                text = multText,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = accent,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 10.sp,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PauseOverlay(
    distance: Int,
    onResume: () -> Unit,
    onRestart: () -> Unit,
    onHome: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.36f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 340.dp)
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(30.dp),
            color = RollSurfacePure.copy(alpha = 0.96f),
            shadowElevation = 18.dp,
            border = BorderStroke(1.dp, RollLightGray.copy(alpha = 0.7f)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 26.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(R.string.paused),
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = RollGraphite,
                        letterSpacing = 3.sp,
                    ),
                )
                Text(
                    text = "${distance}m",
                    style = MaterialTheme.typography.bodyLarge.copy(color = RollMediumGray),
                )
                Spacer(modifier = Modifier.height(6.dp))

                Button(
                    onClick = onResume,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("resume_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RollTurquoise,
                        contentColor = RollSurfacePure,
                    ),
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.resume), style = MaterialTheme.typography.labelLarge)
                }

                SecondaryActionRowButton(
                    modifier = Modifier.testTag("pause_restart_button"),
                    icon = Icons.Rounded.Refresh,
                    label = stringResource(R.string.restart),
                    onClick = onRestart,
                )

                SecondaryActionRowButton(
                    modifier = Modifier.testTag("pause_home_button"),
                    icon = Icons.Rounded.Home,
                    label = stringResource(R.string.home),
                    onClick = onHome,
                )
            }
        }
    }
}

@Composable
private fun GameOverOverlay(
    distance: Int,
    locationBestScore: Int,
    earnedCrystals: Int,
    isNewGlobalRecord: Boolean,
    isNewLocationRecord: Boolean,
    locationTitle: String,
    lastRunRank: Int,
    isDailyChallenge: Boolean,
    scoreMultiplier: Float,
    effectiveScore: Int,
    dailyBonusAwardedPoints: Int,
    dailyBonusAwardedCrystals: Int,
    maxComboCount: Int,
    comboBonusPoints: Int,
    rewardedAdReady: Boolean,
    onWatchRewardedAd: () -> Unit,
    onRestart: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onHome: () -> Unit,
) {
    val multLabel = String.format(Locale.US, "%.1f×", (scoreMultiplier * 10f).roundToInt() / 10f)
    val basePoints = if (isDailyChallenge) effectiveScore + dailyBonusAwardedPoints else distance
    val totalPointsEarned = basePoints + comboBonusPoints
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.36f)),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 356.dp)
                .padding(horizontal = 24.dp),
            shape = RoundedCornerShape(32.dp),
            color = RollSurfacePure.copy(alpha = 0.96f),
            shadowElevation = 20.dp,
            border = BorderStroke(1.dp, RollLightGray.copy(alpha = 0.8f)),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 26.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                when {
                    isDailyChallenge && dailyBonusAwardedPoints > 0 -> {
                        Surface(
                            shape = CircleShape,
                            color = RollTurquoise.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = RollTurquoise,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.daily_cleared_badge),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = RollTurquoise,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    isNewGlobalRecord -> {
                        Surface(
                            shape = CircleShape,
                            color = RollWarningOrange.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = RollWarningOrange,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.new_record),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = RollWarningOrange,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    isNewLocationRecord -> {
                        Surface(
                            shape = CircleShape,
                            color = RollTurquoise.copy(alpha = 0.16f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.EmojiEvents,
                                    contentDescription = null,
                                    tint = RollTurquoise,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = stringResource(R.string.location_record),
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        color = RollTurquoise,
                                        fontWeight = FontWeight.Bold,
                                    ),
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                    }
                    else -> {
                        Text(
                            text = if (isDailyChallenge) {
                                stringResource(R.string.daily_challenge)
                            } else {
                                stringResource(R.string.your_run)
                            },
                            style = MaterialTheme.typography.labelMedium.copy(
                                color = RollMediumGray,
                                letterSpacing = 2.4.sp,
                            ),
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                    }
                }

                Text(
                    text = if (isDailyChallenge) "$effectiveScore" else "${distance}m",
                    style = MaterialTheme.typography.displayLarge.copy(
                        color = RollGraphite,
                        fontSize = 54.sp,
                        letterSpacing = 0.sp,
                    ),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.testTag("gameover_distance"),
                )
                if (isDailyChallenge) {
                    Text(
                        text = stringResource(R.string.distance_mult_fmt, distance, multLabel),
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = RollWarningOrange,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = locationTitle,
                        style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
                    )
                    if (lastRunRank in 1..50) {
                        Surface(
                            shape = CircleShape,
                            color = if (lastRunRank == 1) RollWarningOrange.copy(alpha = 0.16f) else RollWhite,
                            border = BorderStroke(
                                1.dp,
                                if (lastRunRank == 1) RollWarningOrange.copy(alpha = 0.5f) else RollLightGray,
                            ),
                        ) {
                            Text(
                                text = stringResource(R.string.rank_badge_fmt, lastRunRank),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = if (lastRunRank == 1) RollWarningOrange else RollGraphite,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                ),
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                    .testTag("gameover_rank_badge"),
                            )
                        }
                    }
                    if (totalPointsEarned > 0) {
                        Surface(
                            shape = CircleShape,
                            color = RollTurquoise.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, RollTurquoise.copy(alpha = 0.35f)),
                        ) {
                            Text(
                                text = stringResource(R.string.points_badge_fmt, totalPointsEarned),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = RollTurquoise,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                ),
                                modifier = Modifier
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                                    .testTag("gameover_points_badge"),
                            )
                        }
                    }
                }
                if (isDailyChallenge && (dailyBonusAwardedPoints > 0 || dailyBonusAwardedCrystals > 0)) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = RollWarningOrange.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, RollWarningOrange.copy(alpha = 0.42f)),
                    ) {
                        Text(
                            text = stringResource(
                                R.string.daily_bonus_fmt,
                                dailyBonusAwardedPoints,
                                dailyBonusAwardedCrystals,
                            ),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = RollWarningOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                            ),
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("gameover_daily_bonus_badge"),
                        )
                    }
                }
                if (comboBonusPoints > 0) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Surface(
                        shape = CircleShape,
                        color = RollBlue.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, RollBlue.copy(alpha = 0.42f)),
                    ) {
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                                .testTag("gameover_combo_badge"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bolt,
                                contentDescription = null,
                                tint = RollBlue,
                                modifier = Modifier.size(13.dp),
                            )
                            Text(
                                text = stringResource(R.string.combo_badge_fmt, comboBonusPoints),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = RollBlue,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                ),
                            )
                            if (maxComboCount >= 2) {
                                Text(
                                    text = "· ${stringResource(R.string.max_combo_fmt, maxComboCount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = RollGraphite.copy(alpha = 0.72f),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 10.sp,
                                    ),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(RollWhite)
                        .padding(vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    StatColumn(
                        label = stringResource(R.string.best_score),
                        value = "${locationBestScore}m",
                        accent = RollWarningOrange,
                    )
                    Box(
                        modifier = Modifier
                            .width(1.dp)
                            .height(34.dp)
                            .background(RollLightGray),
                    )
                    StatColumn(
                        label = stringResource(R.string.earned),
                        value = "+$earnedCrystals",
                        accent = RollTurquoise,
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onRestart,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp)
                        .testTag("restart_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RollGraphite,
                        contentColor = RollWhite,
                    ),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(22.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.restart),
                        style = MaterialTheme.typography.labelLarge.copy(fontSize = 15.sp),
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    SecondaryActionRowButton(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("gameover_leaderboard_button"),
                        icon = Icons.Rounded.Leaderboard,
                        label = stringResource(R.string.scores),
                        onClick = onOpenLeaderboard,
                    )
                    SecondaryActionRowButton(
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_button"),
                        icon = Icons.Rounded.Home,
                        label = stringResource(R.string.home),
                        onClick = onHome,
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                val watchAdDesc = stringResource(R.string.watch_ad_reward_desc, REWARDED_COINS_AMOUNT)
                Button(
                    onClick = onWatchRewardedAd,
                    enabled = rewardedAdReady,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .semantics { contentDescription = watchAdDesc }
                        .testTag("rewarded_ad_button"),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RollTurquoise.copy(alpha = 0.16f),
                        contentColor = RollTurquoise,
                        disabledContainerColor = RollWhite,
                        disabledContentColor = RollMediumGray.copy(alpha = 0.72f),
                    ),
                    border = BorderStroke(
                        1.dp,
                        if (rewardedAdReady) RollTurquoise.copy(alpha = 0.55f) else RollLightGray,
                    ),
                    elevation = ButtonDefaults.buttonElevation(
                        defaultElevation = 0.dp,
                        pressedElevation = 0.dp,
                    ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayCircle,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (rewardedAdReady) {
                            stringResource(R.string.watch_ad_reward_fmt, REWARDED_COINS_AMOUNT)
                        } else {
                            stringResource(R.string.ad_loading_label)
                        },
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.6.sp,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String, accent: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium.copy(
                color = accent,
                fontWeight = FontWeight.Bold,
            ),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(color = RollMediumGray),
        )
    }
}

@Composable
private fun MetricPill(
    isDarkSky: Boolean,
    icon: @Composable () -> Unit,
    label: String?,
    value: String,
    onClick: (() -> Unit)? = null,
    showChevron: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val pillModifier = if (onClick != null) {
        modifier
            .height(48.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick)
    } else {
        modifier
    }
    Surface(
        modifier = pillModifier,
        shape = CircleShape,
        color = if (isDarkSky) RollGraphite.copy(alpha = 0.62f) else RollSurfacePure.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, if (isDarkSky) Color.White.copy(alpha = 0.18f) else RollLightGray),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            icon()
            if (label != null) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = if (isDarkSky) RollWhite.copy(alpha = 0.72f) else RollMediumGray,
                    ),
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium.copy(
                    color = if (isDarkSky) RollWhite else RollGraphite,
                    fontWeight = FontWeight.Bold,
                ),
            )
            if (showChevron) {
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (isDarkSky) RollWhite.copy(alpha = 0.65f) else RollMediumGray,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun CompactCrystalChip(count: Int, isDarkSky: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = if (isDarkSky) RollGraphite.copy(alpha = 0.62f) else RollSurfacePure.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, if (isDarkSky) Color.White.copy(alpha = 0.18f) else RollLightGray),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Diamond,
                contentDescription = stringResource(R.string.crystal_icon_desc),
                tint = RollTurquoise,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleMedium.copy(
                    color = if (isDarkSky) RollWhite else RollGraphite,
                    fontWeight = FontWeight.Bold,
                ),
                modifier = Modifier.testTag("hud_crystals"),
            )
        }
    }
}

@Composable
private fun PauseCircleButton(onClick: () -> Unit, isDarkSky: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier
            .size(48.dp)
            .testTag("pause_button"),
        shape = CircleShape,
        color = if (isDarkSky) RollGraphite.copy(alpha = 0.62f) else RollSurfacePure.copy(alpha = 0.86f),
        border = BorderStroke(1.dp, if (isDarkSky) Color.White.copy(alpha = 0.18f) else RollLightGray),
    ) {
        IconButton(onClick = onClick) {
            Icon(
                imageVector = Icons.Rounded.Pause,
                contentDescription = stringResource(R.string.pause_button_desc),
                tint = if (isDarkSky) RollWhite else RollGraphite,
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

@Composable
private fun SecondaryGlassButton(
    isDarkSky: Boolean,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .height(52.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = if (isDarkSky) RollGraphite.copy(alpha = 0.68f) else RollSurfacePure.copy(alpha = 0.90f),
        border = BorderStroke(1.dp, if (isDarkSky) Color.White.copy(alpha = 0.22f) else RollLightGray),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (isDarkSky) RollWhite else RollGraphite,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium.copy(
                    color = if (isDarkSky) RollWhite else RollGraphite,
                    letterSpacing = 1.2.sp,
                ),
            )
        }
    }
}

@Composable
private fun SecondaryActionRowButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        shape = CircleShape,
        color = RollWhite,
        border = BorderStroke(1.dp, RollLightGray),
    ) {
        Row(
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(icon, contentDescription = null, tint = RollGraphite, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(color = RollGraphite, fontSize = 13.sp),
            )
        }
    }
}

@Composable
private fun DailyChallengeBanner(
    challenge: DailyChallenge,
    progress: SaveManager.DailyProgress,
    isDarkSky: Boolean,
    onClick: () -> Unit,
) {
    val accentColor = if (progress.completed) RollTurquoise else RollWarningOrange
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("daily_challenge_card"),
        shape = RoundedCornerShape(20.dp),
        color = if (isDarkSky) RollGraphite.copy(alpha = 0.72f) else RollSurfacePure.copy(alpha = 0.90f),
        border = BorderStroke(
            width = 1.2.dp,
            color = accentColor.copy(alpha = if (progress.completed) 0.55f else 0.45f),
        ),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accentColor.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (progress.completed) Icons.Rounded.CheckCircle else Icons.Rounded.CalendarToday,
                        contentDescription = stringResource(R.string.daily_open_desc),
                        tint = accentColor,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.daily_short),
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.1.sp,
                                fontSize = 10.sp,
                            ),
                        )
                        Text(
                            text = "· ${challenge.dateLabel}",
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isDarkSky) RollWhite.copy(alpha = 0.65f) else RollMediumGray,
                                fontSize = 10.sp,
                            ),
                        )
                        if (progress.streak > 0) {
                            Icon(
                                imageVector = Icons.Rounded.LocalFireDepartment,
                                contentDescription = null,
                                tint = RollWarningOrange,
                                modifier = Modifier.size(12.dp),
                            )
                            Text(
                                text = "${progress.streak}",
                                style = MaterialTheme.typography.labelSmall.copy(
                                    color = RollWarningOrange,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 10.sp,
                                ),
                            )
                        }
                    }
                    Text(
                        text = "${challenge.title} · ${challenge.modifiers.joinToString(" + ") { it.shortLabel }}",
                        maxLines = 1,
                        style = MaterialTheme.typography.labelMedium.copy(
                            color = if (isDarkSky) RollWhite else RollGraphite,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = accentColor.copy(alpha = if (isDarkSky) 0.24f else 0.14f),
                ) {
                    Text(
                        text = challenge.formattedMultiplier(),
                        style = MaterialTheme.typography.labelSmall.copy(
                            color = accentColor,
                            fontWeight = FontWeight.Bold,
                        ),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = if (isDarkSky) RollWhite.copy(alpha = 0.7f) else RollMediumGray,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

