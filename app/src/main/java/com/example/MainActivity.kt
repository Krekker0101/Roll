package com.example

import android.app.ActivityManager
import android.content.Context
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.roll.ads.REWARDED_COINS_AMOUNT
import com.example.roll.cloud.CloudLeaderboardRepository
import com.example.roll.core.BallSkin
import com.example.roll.core.BallTexture
import com.example.roll.core.BallTrail
import com.example.roll.core.DailyChallenge
import com.example.roll.core.GameLocation
import com.example.roll.core.GameWorld
import com.example.roll.core.HapticEvent
import com.example.roll.core.UiSnapshot
import com.example.roll.data.RollDatabase
import com.example.roll.data.ScoreRepository
import com.example.roll.input.InputController
import com.example.roll.systems.AudioManager
import com.example.roll.systems.HapticController
import com.example.roll.systems.HapticSignal
import com.example.roll.systems.SaveManager
import com.example.roll.ui.GameUiOverlay
import com.example.roll.ui.LeaderboardTab
import com.example.roll.ui.LeaderboardViewModel
import com.example.roll.ui.RollGLSurfaceView
import com.example.ui.theme.RollTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private lateinit var saveManager: SaveManager
    private lateinit var leaderboardViewModel: LeaderboardViewModel
    private lateinit var audioManager: AudioManager
    private lateinit var hapticController: HapticController
    private lateinit var inputController: InputController
    private lateinit var gameWorld: GameWorld
    private var glSurfaceView: RollGLSurfaceView? = null

    @Volatile
    private var hapticsEnabledFlag = true

    private val snapshotFlow = MutableStateFlow(UiSnapshot())
    private val dailyProgressFlow = MutableStateFlow(
        SaveManager.DailyProgress(
            dayKey = "",
            bestDistance = 0,
            bestScore = 0,
            completed = false,
            streak = 0,
        ),
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.decorView.setBackgroundColor(0xFF141B24.toInt())

        val supportsEs3 = checkOpenGlEs3Support()
        if (!supportsEs3) {
            setContent {
                RollTheme {
                    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(32.dp)) {
                            Text(
                                text = stringResource(R.string.gles3_unsupported),
                                style = MaterialTheme.typography.bodyLarge,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
            return
        }

        saveManager = SaveManager(this)
        val initialLocation = GameLocation.fromId(saveManager.selectedLocationId)
        hapticsEnabledFlag = saveManager.hapticsEnabled
        hapticController = HapticController(this).apply {
            enabled = hapticsEnabledFlag
        }
        audioManager = AudioManager(this).apply {
            sfxVolume = saveManager.sfxVolume
            musicVolume = saveManager.musicVolume
            sfxEnabled = saveManager.sfxEnabled
            musicEnabled = saveManager.musicEnabled
        }
        inputController = InputController().apply {
            sensitivity = saveManager.sensitivity
        }
        val scoreRepo = ScoreRepository(RollDatabase.getInstance(this).scoreDao())
        val cloudLeaderboardRepo = CloudLeaderboardRepository(this)
        leaderboardViewModel = ViewModelProvider(
            this,
            LeaderboardViewModel.Factory(
                repository = scoreRepo,
                cloudRepository = cloudLeaderboardRepo,
                saveManager = saveManager,
                onBestsCleared = {
                    if (::gameWorld.isInitialized) {
                        gameWorld.refreshFromSave()
                    }
                },
            ),
        )[LeaderboardViewModel::class.java]

        val dailyChallenge = DailyChallenge.today()
        dailyProgressFlow.value = saveManager.getDailyProgress(dailyChallenge.dayKey)

        gameWorld = GameWorld(
            inputState = inputController.state,
            saveManager = saveManager,
            audioManager = audioManager,
            onHapticSignal = { signal ->
                if (::hapticController.isInitialized) {
                    hapticController.dispatch(signal, window.decorView)
                }
            },
            onRollingHaptics = { speedRatio, lateralRatio, grounded, falling, wetness ->
                if (::hapticController.isInitialized) {
                    hapticController.updateRollingGrain(speedRatio, lateralRatio, grounded, falling, wetness)
                }
            },
            onRunFinished = { event -> leaderboardViewModel.recordFinishedRun(event) },
            onDailyRunCompleted = { result -> dailyProgressFlow.value = result.progress },
            onSnapshot = { snap -> snapshotFlow.value = snap },
        )
        snapshotFlow.value = UiSnapshot(
            gameState = gameWorld.gameState,
            bestScore = saveManager.bestScore,
            locationBestScore = saveManager.getBestScoreForLocation(initialLocation.id),
            currentLocationId = initialLocation.id,
            totalCrystals = saveManager.totalCrystals,
            scorePoints = saveManager.scorePoints,
            weatherEnabled = saveManager.weatherEnabled,
        )

        setContent {
            RollTheme {
                val snapshot by snapshotFlow.collectAsState()
                val dailyProgress by dailyProgressFlow.collectAsState()
                val leaderboardState by leaderboardViewModel.uiState.collectAsStateWithLifecycle()
                val lastRunRank by leaderboardViewModel.lastRunRank.collectAsStateWithLifecycle()
                var showDaily by remember { mutableStateOf(false) }
                var showCollection by remember { mutableStateOf(false) }
                var showSettings by remember { mutableStateOf(false) }
                var showLeaderboard by remember { mutableStateOf(false) }
                var unlockedBalls by remember { mutableStateOf(saveManager.getUnlockedBalls()) }
                var selectedBallId by remember { mutableStateOf(saveManager.selectedBallId) }
                var unlockedTextures by remember { mutableStateOf(saveManager.getUnlockedTextures()) }
                var selectedTextureId by remember { mutableStateOf(saveManager.selectedTextureId) }
                var unlockedTrails by remember { mutableStateOf(saveManager.getUnlockedTrails()) }
                var selectedTrailId by remember { mutableStateOf(saveManager.selectedTrailId) }
                var selectedLocation by remember { mutableStateOf(initialLocation) }
                var sfxEnabled by remember { mutableStateOf(saveManager.sfxEnabled) }
                var sfxVolume by remember { mutableFloatStateOf(saveManager.sfxVolume) }
                var musicEnabled by remember { mutableStateOf(saveManager.musicEnabled) }
                var musicVolume by remember { mutableFloatStateOf(saveManager.musicVolume) }
                var hapticsEnabled by remember { mutableStateOf(saveManager.hapticsEnabled) }
                var weatherEnabled by remember { mutableStateOf(saveManager.weatherEnabled) }
                var sensitivity by remember { mutableFloatStateOf(saveManager.sensitivity) }
                var qualityProfile by remember { mutableStateOf(saveManager.qualityProfile) }

                Box(modifier = Modifier.fillMaxSize()) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            RollGLSurfaceView(ctx, gameWorld, inputController).also {
                                glSurfaceView = it
                            }
                        },
                    )

                    GameUiOverlay(
                        snapshot = snapshot,
                        selectedLocation = selectedLocation,
                        dailyChallenge = dailyChallenge,
                        dailyProgress = dailyProgress,
                        showDailySheet = showDaily,
                        showCollectionSheet = showCollection,
                        showSettingsSheet = showSettings,
                        showLeaderboardSheet = showLeaderboard,
                        leaderboardState = leaderboardState,
                        lastRunRank = lastRunRank,
                        unlockedBalls = unlockedBalls,
                        selectedBallId = selectedBallId,
                        unlockedTextures = unlockedTextures,
                        selectedTextureId = selectedTextureId,
                        unlockedTrails = unlockedTrails,
                        selectedTrailId = selectedTrailId,
                        sfxEnabled = sfxEnabled,
                        sfxVolume = sfxVolume,
                        musicEnabled = musicEnabled,
                        musicVolume = musicVolume,
                        hapticsEnabled = hapticsEnabled,
                        weatherEnabled = weatherEnabled,
                        sensitivity = sensitivity,
                        qualityProfile = qualityProfile,
                        onPlay = {
                            leaderboardViewModel.resetLastRunRank()
                            gameWorld.requestCommand(GameWorld.WorldCommand.START_GAME)
                        },
                        onPause = {
                            inputController.reset()
                            gameWorld.requestCommand(GameWorld.WorldCommand.PAUSE)
                        },
                        onResume = {
                            inputController.reset()
                            gameWorld.requestCommand(GameWorld.WorldCommand.RESUME)
                        },
                        onRestart = {
                            audioManager.playUiClick()
                            leaderboardViewModel.resetLastRunRank()
                            inputController.reset()
                            gameWorld.requestCommand(GameWorld.WorldCommand.RESTART)
                        },
                        onHome = {
                            audioManager.playUiClick()
                            leaderboardViewModel.resetLastRunRank()
                            inputController.reset()
                            gameWorld.requestCommand(GameWorld.WorldCommand.GO_HOME)
                        },
                        onRewardedCoins = {
                            val updatedCrystals = saveManager.addCrystals(REWARDED_COINS_AMOUNT)
                            gameWorld.totalCrystals = updatedCrystals
                            snapshotFlow.value = snapshotFlow.value.copy(totalCrystals = updatedCrystals)
                            audioManager.playNewRecord()
                            if (hapticsEnabledFlag && ::hapticController.isInitialized) {
                                hapticController.dispatch(HapticSignal.Record, window.decorView)
                            }
                        },
                        onOpenDaily = {
                            audioManager.playUiClick()
                            showDaily = true
                        },
                        onCloseDaily = {
                            audioManager.playUiClick()
                            showDaily = false
                        },
                        onStartDaily = {
                            audioManager.playUiClick()
                            showDaily = false
                            leaderboardViewModel.resetLastRunRank()
                            inputController.reset()
                            gameWorld.startDailyChallenge(dailyChallenge)
                        },
                        onOpenCollection = {
                            audioManager.playUiClick()
                            showCollection = true
                        },
                        onCloseCollection = {
                            audioManager.playUiClick()
                            showCollection = false
                        },
                        onOpenSettings = {
                            audioManager.playUiClick()
                            showSettings = true
                        },
                        onCloseSettings = {
                            audioManager.playUiClick()
                            showSettings = false
                        },
                        onOpenLeaderboard = { filterLocId, initialTab ->
                            audioManager.playUiClick()
                            leaderboardViewModel.prepareOpen(filterLocId, initialTab)
                            if (initialTab == LeaderboardTab.CLOUD) {
                                leaderboardViewModel.trySilentGoogleSignIn(this@MainActivity)
                            }
                            showLeaderboard = true
                        },
                        onCloseLeaderboard = {
                            audioManager.playUiClick()
                            showLeaderboard = false
                        },
                        onSelectLeaderboardTab = { tab ->
                            audioManager.playUiClick()
                            leaderboardViewModel.selectTab(tab)
                            if (tab == LeaderboardTab.CLOUD) {
                                leaderboardViewModel.trySilentGoogleSignIn(this@MainActivity)
                            }
                        },
                        onSelectLeaderboardMetric = { metric ->
                            audioManager.playUiClick()
                            leaderboardViewModel.selectMetric(metric)
                        },
                        onSelectLeaderboardFilter = { filterLocId ->
                            audioManager.playUiClick()
                            leaderboardViewModel.selectLocationFilter(filterLocId)
                        },
                        onClearScores = { filterLocId ->
                            audioManager.playUiClick()
                            leaderboardViewModel.clearScores(filterLocId)
                        },
                        onSignInGoogle = {
                            audioManager.playUiClick()
                            leaderboardViewModel.signInWithGoogle(this@MainActivity)
                        },
                        onSignOutGoogle = {
                            audioManager.playUiClick()
                            leaderboardViewModel.signOut(this@MainActivity)
                        },
                        onSyncCloud = {
                            audioManager.playUiClick()
                            leaderboardViewModel.syncLocalBestsToCloud()
                        },
                        onRetryCloud = {
                            audioManager.playUiClick()
                            leaderboardViewModel.retryCloudLoad()
                        },
                        onSelectLocation = { loc ->
                            selectedLocation = loc
                            saveManager.selectedLocationId = loc.id
                            gameWorld.setLocation(loc)
                            audioManager.playUiClick()
                            triggerHaptic(HapticEvent.CRYSTAL)
                        },
                        onSelectOrUnlockBall = { skin: BallSkin ->
                            if (unlockedBalls.contains(skin.id) || skin.scoreCost == 0) {
                                saveManager.selectedBallId = skin.id
                                selectedBallId = skin.id
                                gameWorld.currentSkin = skin
                                audioManager.playCrystal()
                                triggerHaptic(HapticEvent.CRYSTAL)
                            } else if (saveManager.spendScorePoints(skin.scoreCost)) {
                                saveManager.unlockBall(skin.id)
                                saveManager.selectedBallId = skin.id
                                unlockedBalls = saveManager.getUnlockedBalls()
                                selectedBallId = skin.id
                                gameWorld.refreshFromSave()
                                audioManager.playNewRecord()
                                triggerHaptic(HapticEvent.JUMP)
                            }
                        },
                        onSelectOrUnlockTexture = { texture: BallTexture ->
                            if (unlockedTextures.contains(texture.id) || texture.scoreCost == 0) {
                                saveManager.selectedTextureId = texture.id
                                selectedTextureId = texture.id
                                gameWorld.currentTexture = texture
                                audioManager.playCrystal()
                                triggerHaptic(HapticEvent.CRYSTAL)
                            } else if (saveManager.spendScorePoints(texture.scoreCost)) {
                                saveManager.unlockTexture(texture.id)
                                saveManager.selectedTextureId = texture.id
                                unlockedTextures = saveManager.getUnlockedTextures()
                                selectedTextureId = texture.id
                                gameWorld.refreshFromSave()
                                audioManager.playNewRecord()
                                triggerHaptic(HapticEvent.JUMP)
                            }
                        },
                        onSelectOrUnlockTrail = { trail: BallTrail ->
                            if (unlockedTrails.contains(trail.id) || trail.scoreCost == 0) {
                                saveManager.selectedTrailId = trail.id
                                selectedTrailId = trail.id
                                gameWorld.currentTrail = trail
                                audioManager.playCrystal()
                                triggerHaptic(HapticEvent.CRYSTAL)
                            } else if (saveManager.spendScorePoints(trail.scoreCost)) {
                                saveManager.unlockTrail(trail.id)
                                saveManager.selectedTrailId = trail.id
                                unlockedTrails = saveManager.getUnlockedTrails()
                                selectedTrailId = trail.id
                                gameWorld.refreshFromSave()
                                audioManager.playNewRecord()
                                triggerHaptic(HapticEvent.JUMP)
                            }
                        },
                        onSfxChange = { enabled ->
                            if (enabled) {
                                val restored = AudioManager.restoreVolumeOnUnmute(sfxVolume)
                                sfxVolume = restored
                                saveManager.sfxVolume = restored
                                audioManager.sfxVolume = restored
                            }
                            sfxEnabled = enabled
                            saveManager.sfxEnabled = enabled
                            audioManager.sfxEnabled = enabled
                            if (enabled) audioManager.playSfxPreview()
                        },
                        onSfxVolumeChange = { value ->
                            val clamped = value.coerceIn(0f, 1f)
                            sfxVolume = clamped
                            saveManager.sfxVolume = clamped
                            audioManager.sfxVolume = clamped
                            if (clamped > 0.01f && !sfxEnabled) {
                                sfxEnabled = true
                                saveManager.sfxEnabled = true
                                audioManager.sfxEnabled = true
                            }
                        },
                        onSfxPreview = {
                            if (sfxEnabled && sfxVolume > 0.01f) {
                                audioManager.playSfxPreview()
                            }
                        },
                        onMusicChange = { enabled ->
                            if (enabled) {
                                val restored = AudioManager.restoreVolumeOnUnmute(musicVolume)
                                musicVolume = restored
                                saveManager.musicVolume = restored
                                audioManager.musicVolume = restored
                            }
                            musicEnabled = enabled
                            saveManager.musicEnabled = enabled
                            audioManager.musicEnabled = enabled
                        },
                        onMusicVolumeChange = { value ->
                            val clamped = value.coerceIn(0f, 1f)
                            musicVolume = clamped
                            saveManager.musicVolume = clamped
                            audioManager.musicVolume = clamped
                            if (clamped > 0.01f && !musicEnabled) {
                                musicEnabled = true
                                saveManager.musicEnabled = true
                                audioManager.musicEnabled = true
                            }
                        },
                        onHapticsChange = { enabled ->
                            hapticsEnabled = enabled
                            hapticsEnabledFlag = enabled
                            if (::hapticController.isInitialized) hapticController.enabled = enabled
                            saveManager.hapticsEnabled = enabled
                        },
                        onWeatherChange = { enabled ->
                            weatherEnabled = enabled
                            saveManager.weatherEnabled = enabled
                            gameWorld.weatherEnabled = enabled
                            audioManager.playUiClick()
                        },
                        onSensitivityChange = { value ->
                            sensitivity = value
                            saveManager.sensitivity = value
                            inputController.sensitivity = value
                        },
                        onQualityChange = { profile ->
                            qualityProfile = profile
                            saveManager.qualityProfile = profile
                            gameWorld.qualityProfile = profile
                            glSurfaceView?.applyQualityScale(profile)
                        },
                    )
                }
            }
        }
    }

    private fun triggerHaptic(event: HapticEvent) {
        if (!hapticsEnabledFlag) return
        val signal = when (event) {
            HapticEvent.CRYSTAL -> HapticSignal.Crystal(comboCount = 1)
            HapticEvent.JUMP -> HapticSignal.Boost
            HapticEvent.CURB -> HapticSignal.Curb(impactSpeed = 2.2f)
            HapticEvent.LAND -> HapticSignal.Landing(impactSpeed = 4.0f)
            HapticEvent.CRASH -> HapticSignal.Crash(rotatingBeam = false, impactSpeed = 12f)
        }
        if (::hapticController.isInitialized) {
            hapticController.dispatch(signal, window.decorView)
        } else {
            runOnUiThread {
                window.decorView.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            }
        }
    }

    private fun checkOpenGlEs3Support(): Boolean {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.deviceConfigurationInfo.reqGlEsVersion >= 0x30000
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.navigationBars())
    }

    override fun onResume() {
        super.onResume()
        if (::audioManager.isInitialized) audioManager.onResume()
        glSurfaceView?.onResume()
    }

    override fun onPause() {
        super.onPause()
        if (::inputController.isInitialized) inputController.reset()
        if (::gameWorld.isInitialized) gameWorld.requestCommand(GameWorld.WorldCommand.PAUSE)
        if (::hapticController.isInitialized) hapticController.cancel()
        if (::audioManager.isInitialized) audioManager.onPause()
        glSurfaceView?.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus && ::inputController.isInitialized) {
            inputController.reset()
        } else if (hasFocus) {
            window.decorView.postDelayed({ hideSystemBars() }, 1200L)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::hapticController.isInitialized) hapticController.cancel()
        if (::audioManager.isInitialized) audioManager.release()
    }
}
