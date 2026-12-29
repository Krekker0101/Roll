package com.example.roll.ui

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.roll.cloud.AuthResult
import com.example.roll.cloud.CloudLeaderboardEntry
import com.example.roll.cloud.CloudLeaderboardRepository
import com.example.roll.cloud.GoogleAuthHelper
import com.example.roll.cloud.sanitizePublicDisplayName
import com.example.roll.core.FinishedRunEvent
import com.example.roll.core.GameLocation
import com.example.roll.data.LocationBestStats
import com.example.roll.data.ScoreEntry
import com.example.roll.data.ScoreRepository
import com.example.roll.systems.SaveManager
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class LeaderboardTab {
    RANKINGS,
    CLOUD,
    LOCATIONS,
}

enum class LeaderboardMetric {
    SCORE,
    COMBO,
}

data class CloudAuthState(
    val userId: String? = null,
    val displayName: String = "",
    val isSigningIn: Boolean = false,
    val isSyncing: Boolean = false,
    val authError: String? = null,
    val statusMessage: String? = null,
) {
    val isSignedIn: Boolean get() = !userId.isNullOrBlank()
}

data class LeaderboardUiState(
    val activeTab: LeaderboardTab = LeaderboardTab.RANKINGS,
    val activeMetric: LeaderboardMetric = LeaderboardMetric.SCORE,
    val selectedLocationFilterId: String? = null, // null = All locations
    val entries: List<ScoreEntry> = emptyList(),
    val cloudEntries: List<CloudLeaderboardEntry> = emptyList(),
    val cloudLoading: Boolean = false,
    val cloudError: String? = null,
    val cloudAuth: CloudAuthState = CloudAuthState(),
    val locationStats: Map<String, LocationBestStats> = emptyMap(),
    val globalBest: Int = 0,
    val bestCombo: Int = 0,
    val totalRuns: Int = 0,
    val locationsPlayed: Int = 0,
    val latestRunId: Long? = null,
    val latestRunRank: Int = 0,
) {
    val cloudTopScore: Int
        get() = cloudEntries.maxOfOrNull { it.distanceMeters } ?: 0

    val cloudTopCombo: Int
        get() = cloudEntries.maxOfOrNull { it.maxCombo } ?: 0

    val cloudPlayerCount: Int
        get() = cloudEntries.map { it.userId }.distinct().size
}

@OptIn(ExperimentalCoroutinesApi::class)
class LeaderboardViewModel(
    private val repository: ScoreRepository,
    private val cloudRepository: CloudLeaderboardRepository,
    private val saveManager: SaveManager,
    private val onBestsCleared: () -> Unit,
) : ViewModel() {

    private val activeTabFlow = MutableStateFlow(LeaderboardTab.RANKINGS)
    private val activeMetricFlow = MutableStateFlow(LeaderboardMetric.SCORE)
    private val filterLocationFlow = MutableStateFlow<String?>(null)
    private val latestRunIdFlow = MutableStateFlow<Long?>(null)
    private val latestRunRankFlow = MutableStateFlow(0)

    private val cloudRefreshTrigger = MutableStateFlow(0)
    private val cloudLoadingFlow = MutableStateFlow(false)
    private val cloudErrorFlow = MutableStateFlow<String?>(null)
    private val authStateFlow = MutableStateFlow(readCurrentAuthState())

    private val _lastRunRank = MutableStateFlow(0)
    val lastRunRank: StateFlow<Int> = _lastRunRank.asStateFlow()

    private var authListener: FirebaseAuth.AuthStateListener? = null
    private var autoSignInAttempted = false
    private var syncJob: Job? = null

    private val localEntriesFlow = combine(filterLocationFlow, activeMetricFlow) { locId, metric ->
        locId to metric
    }.flatMapLatest { (locId, metric) ->
        when (metric) {
            LeaderboardMetric.SCORE -> {
                if (locId == null) repository.topScoresAll else repository.observeTopScoresForLocation(locId)
            }
            LeaderboardMetric.COMBO -> {
                if (locId == null) repository.topCombosAll else repository.observeTopCombosForLocation(locId)
            }
        }
    }

    private data class CloudQueryKey(
        val userId: String?,
        val locationId: String?,
        val metric: LeaderboardMetric,
        val refreshTick: Int,
    )

    private val cloudEntriesFlow = combine(
        authStateFlow,
        filterLocationFlow,
        activeMetricFlow,
        cloudRefreshTrigger,
    ) { auth, locId, metric, tick ->
        CloudQueryKey(auth.userId, locId, metric, tick)
    }.flatMapLatest { key ->
        if (key.userId.isNullOrBlank()) {
            cloudLoadingFlow.value = false
            cloudErrorFlow.value = null
            flowOf(emptyList())
        } else {
            val source = when (key.metric) {
                LeaderboardMetric.SCORE -> cloudRepository.observeTopScores(locationId = key.locationId)
                LeaderboardMetric.COMBO -> cloudRepository.observeTopCombos(locationId = key.locationId)
            }
            source
                .onStart {
                    cloudLoadingFlow.value = true
                    cloudErrorFlow.value = null
                }
                .onEach {
                    cloudLoadingFlow.value = false
                    cloudErrorFlow.value = null
                }
                .catch { e ->
                    cloudLoadingFlow.value = false
                    cloudErrorFlow.value = e.localizedMessage ?: "Unable to load cloud leaderboard."
                    emit(emptyList())
                }
        }
    }

    private data class MetaSelection(
        val tab: LeaderboardTab,
        val metric: LeaderboardMetric,
        val filterLoc: String?,
        val latestId: Long?,
        val latestRank: Int,
    )

    private val metaFlow = combine(
        activeTabFlow,
        activeMetricFlow,
        filterLocationFlow,
        latestRunIdFlow,
        latestRunRankFlow,
    ) { tab, metric, filterLoc, latestId, latestRank ->
        MetaSelection(tab, metric, filterLoc, latestId, latestRank)
    }

    private data class CloudSnapshotState(
        val entries: List<CloudLeaderboardEntry>,
        val loading: Boolean,
        val error: String?,
        val auth: CloudAuthState,
    )

    private val cloudStateFlow = combine(
        cloudEntriesFlow,
        cloudLoadingFlow,
        cloudErrorFlow,
        authStateFlow,
    ) { entries, loading, error, auth ->
        CloudSnapshotState(entries, loading, error, auth)
    }

    val uiState: StateFlow<LeaderboardUiState> = combine(
        metaFlow,
        localEntriesFlow,
        repository.locationBests,
        cloudStateFlow,
    ) { meta, entries, bestStatsList, cloud ->
        val statsMap = bestStatsList.associateBy { it.locationId }
        val totalRuns = bestStatsList.sumOf { it.runCount }
        val globalBestFromDb = bestStatsList.maxOfOrNull { it.bestDistance } ?: 0
        val globalBest = maxOf(globalBestFromDb, saveManager.bestScore)
        val bestComboFromDb = bestStatsList.maxOfOrNull { it.bestCombo } ?: 0
        val bestCombo = maxOf(bestComboFromDb, saveManager.bestCombo)
        val locationsPlayed = bestStatsList.count { it.bestDistance > 0 || it.runCount > 0 }
        LeaderboardUiState(
            activeTab = meta.tab,
            activeMetric = meta.metric,
            selectedLocationFilterId = meta.filterLoc,
            entries = entries,
            cloudEntries = cloud.entries,
            cloudLoading = cloud.loading,
            cloudError = cloud.error,
            cloudAuth = cloud.auth,
            locationStats = statsMap,
            globalBest = globalBest,
            bestCombo = bestCombo,
            totalRuns = totalRuns,
            locationsPlayed = locationsPlayed,
            latestRunId = meta.latestId,
            latestRunRank = meta.latestRank,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = LeaderboardUiState(
            globalBest = saveManager.bestScore,
            bestCombo = saveManager.bestCombo,
        ),
    )

    init {
        attachAuthListener()
        viewModelScope.launch(Dispatchers.IO) {
            repository.seedLegacyBestIfEmpty(
                legacyBest = saveManager.bestScore,
                defaultLocationId = saveManager.selectedLocationId,
            )
            val allIds = GameLocation.entries.map { it.id }
            var changed = false
            allIds.forEach { locId ->
                val dbBest = repository.getBestForLocation(locId)
                if (dbBest > saveManager.getBestScoreForLocation(locId)) {
                    saveManager.setBestScoreForLocation(locId, dbBest)
                    changed = true
                }
            }
            val dbGlobal = repository.getGlobalBest()
            if (dbGlobal > saveManager.bestScore) {
                saveManager.bestScore = dbGlobal
                changed = true
            }
            val dbBestCombo = repository.getGlobalBestCombo()
            if (dbBestCombo > saveManager.bestCombo) {
                saveManager.bestCombo = dbBestCombo
            }
            if (changed) {
                onBestsCleared()
            }
        }
    }

    private fun attachAuthListener() {
        try {
            val listener = FirebaseAuth.AuthStateListener { firebaseAuth ->
                val user = firebaseAuth.currentUser
                authStateFlow.value = authStateFlow.value.copy(
                    userId = user?.uid,
                    displayName = if (user != null) sanitizePublicDisplayName(user.displayName) else "",
                    isSigningIn = false,
                )
            }
            authListener = listener
            Firebase.auth.addAuthStateListener(listener)
        } catch (_: Exception) {
            // Firebase Auth unavailable in isolated JVM unit test context
        }
    }

    private fun readCurrentAuthState(): CloudAuthState {
        return try {
            val user: FirebaseUser? = Firebase.auth.currentUser
            if (user != null) {
                CloudAuthState(
                    userId = user.uid,
                    displayName = sanitizePublicDisplayName(user.displayName),
                )
            } else {
                CloudAuthState()
            }
        } catch (_: Exception) {
            CloudAuthState()
        }
    }

    fun selectTab(tab: LeaderboardTab) {
        activeTabFlow.value = tab
    }

    fun selectMetric(metric: LeaderboardMetric) {
        activeMetricFlow.value = metric
    }

    fun selectLocationFilter(locationId: String?) {
        filterLocationFlow.value = locationId
    }

    fun prepareOpen(
        initialLocationId: String? = null,
        initialTab: LeaderboardTab = LeaderboardTab.RANKINGS,
    ) {
        activeTabFlow.value = initialTab
        filterLocationFlow.value = initialLocationId
        authStateFlow.value = authStateFlow.value.copy(authError = null, statusMessage = null)
    }

    fun retryCloudLoad() {
        cloudErrorFlow.value = null
        cloudRefreshTrigger.value += 1
    }

    fun trySilentGoogleSignIn(context: Context) {
        if (autoSignInAttempted || authStateFlow.value.isSignedIn) return
        autoSignInAttempted = true
        viewModelScope.launch {
            when (val result = GoogleAuthHelper.attemptAutoSignIn(context)) {
                is AuthResult.Success -> {
                    authStateFlow.value = CloudAuthState(
                        userId = result.user.uid,
                        displayName = sanitizePublicDisplayName(result.user.displayName),
                    )
                    syncLocalBestsToCloud()
                }
                is AuthResult.Cancelled,
                is AuthResult.NoCredential,
                is AuthResult.Error,
                -> {
                    // Stay silently signed out until user explicitly taps Google Sign-In
                }
            }
        }
    }

    fun signInWithGoogle(context: Context) {
        if (authStateFlow.value.isSigningIn) return
        authStateFlow.value = authStateFlow.value.copy(
            isSigningIn = true,
            authError = null,
            statusMessage = null,
        )
        viewModelScope.launch {
            when (val result = GoogleAuthHelper.onGoogleSignInClicked(context)) {
                is AuthResult.Success -> {
                    authStateFlow.value = CloudAuthState(
                        userId = result.user.uid,
                        displayName = sanitizePublicDisplayName(result.user.displayName),
                    )
                    syncLocalBestsToCloud()
                }
                is AuthResult.Cancelled -> {
                    authStateFlow.value = authStateFlow.value.copy(
                        isSigningIn = false,
                        authError = null,
                    )
                }
                is AuthResult.NoCredential -> {
                    authStateFlow.value = authStateFlow.value.copy(
                        isSigningIn = false,
                        authError = "No Google account found on this device.",
                    )
                }
                is AuthResult.Error -> {
                    authStateFlow.value = authStateFlow.value.copy(
                        isSigningIn = false,
                        authError = result.message,
                    )
                }
            }
        }
    }

    fun signOut(context: Context) {
        syncJob?.cancel()
        viewModelScope.launch {
            GoogleAuthHelper.signOut(context)
            authStateFlow.value = CloudAuthState()
            cloudErrorFlow.value = null
            cloudLoadingFlow.value = false
        }
    }

    fun syncLocalBestsToCloud() {
        if (!authStateFlow.value.isSignedIn) return
        if (syncJob?.isActive == true) return
        syncJob = viewModelScope.launch {
            authStateFlow.value = authStateFlow.value.copy(
                isSyncing = true,
                authError = null,
                statusMessage = null,
            )
            var uploadedCount = 0
            var failureMessage: String? = null
            withContext(Dispatchers.IO) {
                GameLocation.entries.forEach { loc ->
                    val bestEntry = repository.getBestScoreEntryForLocation(loc.id)
                    val bestComboEntry = repository.getBestComboEntryForLocation(loc.id)
                    val bestDist = bestEntry?.distanceMeters ?: 0
                    val bestCombo = bestComboEntry?.maxCombo ?: 0
                    if (bestDist <= 0 && bestCombo <= 0) return@forEach

                    val outcome = cloudRepository.submitBestRun(
                        locationId = loc.id,
                        distanceMeters = bestDist,
                        maxCombo = bestCombo,
                        comboBonusPoints = bestComboEntry?.comboBonusPoints ?: 0,
                        crystalsEarned = bestEntry?.crystalsEarned ?: 0,
                        ballId = bestEntry?.ballId ?: saveManager.selectedBallId,
                    )
                    outcome.onSuccess { if (it.uploaded) uploadedCount++ }
                        .onFailure { err ->
                            if (failureMessage == null) {
                                failureMessage = err.localizedMessage ?: "Cloud sync failed."
                            }
                        }
                }
            }
            authStateFlow.value = authStateFlow.value.copy(
                isSyncing = false,
                authError = failureMessage,
                statusMessage = when {
                    failureMessage != null -> null
                    uploadedCount > 0 -> "Synced $uploadedCount track${if (uploadedCount == 1) "" else "s"}"
                    else -> "Already up to date"
                },
            )
            cloudRefreshTrigger.value += 1
        }
    }

    fun resetLastRunRank() {
        _lastRunRank.value = 0
        latestRunRankFlow.value = 0
    }

    fun recordFinishedRun(event: FinishedRunEvent) {
        viewModelScope.launch(Dispatchers.IO) {
            if (event.maxCombo > saveManager.bestCombo) {
                saveManager.bestCombo = event.maxCombo
            }
            val result = repository.recordRun(
                locationId = event.locationId,
                distanceMeters = event.distanceMeters,
                crystalsEarned = event.crystalsEarned,
                ballId = event.ballId,
                deathReason = event.deathReason,
                maxCombo = event.maxCombo,
                comboBonusPoints = event.comboBonusPoints,
            )
            if (result != null) {
                latestRunIdFlow.value = result.entryId
                latestRunRankFlow.value = result.rankInLocation
                _lastRunRank.value = result.rankInLocation
            } else {
                latestRunIdFlow.value = null
                latestRunRankFlow.value = 0
                _lastRunRank.value = 0
            }

            if (authStateFlow.value.isSignedIn) {
                cloudRepository.submitBestRun(
                    locationId = event.locationId,
                    distanceMeters = event.distanceMeters,
                    maxCombo = event.maxCombo,
                    comboBonusPoints = event.comboBonusPoints,
                    crystalsEarned = event.crystalsEarned,
                    ballId = event.ballId,
                )
            }
        }
    }

    fun clearScores(locationId: String?) {
        val allIds = GameLocation.entries.map { it.id }
        viewModelScope.launch(Dispatchers.IO) {
            if (locationId == null) {
                repository.clearAll()
                saveManager.clearAllBests(allIds)
            } else {
                repository.clearLocation(locationId)
                saveManager.clearLocationBest(locationId, allIds)
                saveManager.bestCombo = repository.getGlobalBestCombo()
            }
            latestRunIdFlow.value = null
            latestRunRankFlow.value = 0
            _lastRunRank.value = 0
            onBestsCleared()
        }
    }

    override fun onCleared() {
        super.onCleared()
        authListener?.let { listener ->
            try {
                Firebase.auth.removeAuthStateListener(listener)
            } catch (_: Exception) {
            }
        }
    }

    class Factory(
        private val repository: ScoreRepository,
        private val cloudRepository: CloudLeaderboardRepository,
        private val saveManager: SaveManager,
        private val onBestsCleared: () -> Unit,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return LeaderboardViewModel(repository, cloudRepository, saveManager, onBestsCleared) as T
        }
    }
}
