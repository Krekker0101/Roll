package com.example.roll.cloud

import android.content.Context
import com.example.R
import com.example.roll.core.GameLocation
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Outcome of submitting a player's finished run to the cloud leaderboard.
 */
data class CloudSyncOutcome(
    val uploaded: Boolean,
    val improvedDistance: Boolean,
    val improvedCombo: Boolean,
)

/**
 * Repository for the shared Firebase Firestore cloud leaderboard.
 * Always connects to the provisioned named database from R.string.firestore_database_id.
 */
class CloudLeaderboardRepository(
    context: Context,
) {
    private val databaseId: String =
        context.applicationContext.getString(R.string.firestore_database_id)

    private val db: FirebaseFirestore by lazy {
        FirebaseFirestore.getInstance(databaseId)
    }

    private val leaderboardRef
        get() = db.collection(COLLECTION_LEADERBOARD)

    private fun requireUserId(): String =
        Firebase.auth.currentUser?.uid
            ?: throw IllegalStateException("Google sign-in is required for the cloud leaderboard.")

    /**
     * Streams top cloud scores ordered by distanceMeters descending.
     * Uses single-field Firestore queries so no composite index setup is required.
     */
    fun observeTopScores(
        locationId: String? = null,
        limitCount: Long = 100L,
    ): Flow<List<CloudLeaderboardEntry>> {
        val query: Query = if (locationId != null) {
            leaderboardRef.whereEqualTo("locationId", locationId).limit(limitCount)
        } else {
            leaderboardRef.orderBy("distanceMeters", Query.Direction.DESCENDING).limit(limitCount)
        }
        return query.snapshots()
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { CloudLeaderboardEntry.fromSnapshot(it) }
                    .sortedWith(
                        compareByDescending<CloudLeaderboardEntry> { it.distanceMeters }
                            .thenByDescending { it.maxCombo }
                            .thenByDescending { it.updatedAtMillis },
                    )
            }
            .catch { e ->
                val unwrapped = e.unwrapFirestoreException()
                if (unwrapped != null) {
                    handleFirestoreError(unwrapped, OperationType.LIST, COLLECTION_LEADERBOARD)
                    throw unwrapped
                }
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, COLLECTION_LEADERBOARD)
                throw e
            }
    }

    /**
     * Streams top cloud combo streaks ordered by maxCombo descending.
     * Uses single-field Firestore queries so no composite index setup is required.
     */
    fun observeTopCombos(
        locationId: String? = null,
        limitCount: Long = 100L,
    ): Flow<List<CloudLeaderboardEntry>> {
        val query: Query = if (locationId != null) {
            leaderboardRef.whereEqualTo("locationId", locationId).limit(limitCount)
        } else {
            leaderboardRef.orderBy("maxCombo", Query.Direction.DESCENDING).limit(limitCount)
        }
        return query.snapshots()
            .map { snapshot ->
                snapshot.documents
                    .mapNotNull { CloudLeaderboardEntry.fromSnapshot(it) }
                    .filter { it.maxCombo > 0 }
                    .sortedWith(
                        compareByDescending<CloudLeaderboardEntry> { it.maxCombo }
                            .thenByDescending { it.comboBonusPoints }
                            .thenByDescending { it.distanceMeters }
                            .thenByDescending { it.updatedAtMillis },
                    )
            }
            .catch { e ->
                val unwrapped = e.unwrapFirestoreException()
                if (unwrapped != null) {
                    handleFirestoreError(unwrapped, OperationType.LIST, COLLECTION_LEADERBOARD)
                    throw unwrapped
                }
                if (e is CancellationException) throw e
                handleFirestoreError(e, OperationType.LIST, COLLECTION_LEADERBOARD)
                throw e
            }
    }

    /**
     * Atomically creates or monotonically improves the signed-in user's record for a location.
     * Matches firestore.rules invariants: immutable userId/locationId/createdAt, no score downgrades.
     */
    suspend fun submitBestRun(
        locationId: String,
        distanceMeters: Int,
        maxCombo: Int,
        comboBonusPoints: Int,
        crystalsEarned: Int,
        ballId: String,
    ): Result<CloudSyncOutcome> {
        if (distanceMeters <= 0 && maxCombo <= 0) {
            return Result.success(CloudSyncOutcome(uploaded = false, improvedDistance = false, improvedCombo = false))
        }
        if (GameLocation.entries.none { it.id == locationId }) {
            return Result.failure(IllegalArgumentException("Unknown locationId: $locationId"))
        }

        val user = Firebase.auth.currentUser
            ?: return Result.failure(IllegalStateException("Not signed in."))
        val uid = user.uid
        val displayName = sanitizePublicDisplayName(user.displayName)
        val docId = CloudLeaderboardEntry.documentIdFor(uid, locationId)
        val path = "$COLLECTION_LEADERBOARD/$docId"
        val docRef = leaderboardRef.document(docId)

        return try {
            val outcome = db.runTransaction { transaction ->
                val existingSnap = transaction.get(docRef)
                if (!existingSnap.exists()) {
                    transaction.set(
                        docRef,
                        CloudLeaderboardEntry.createPayload(
                            userId = uid,
                            displayName = displayName,
                            locationId = locationId,
                            distanceMeters = distanceMeters,
                            maxCombo = maxCombo,
                            comboBonusPoints = comboBonusPoints,
                            crystalsEarned = crystalsEarned,
                            ballId = ballId,
                        ),
                    )
                    CloudSyncOutcome(
                        uploaded = true,
                        improvedDistance = distanceMeters > 0,
                        improvedCombo = maxCombo > 0,
                    )
                } else {
                    val data = existingSnap.data.orEmpty()
                    val prevDist = (data["distanceMeters"] as? Number)?.toInt() ?: 0
                    val prevCombo = (data["maxCombo"] as? Number)?.toInt() ?: 0
                    val prevBonus = (data["comboBonusPoints"] as? Number)?.toInt() ?: 0
                    val prevCrystals = (data["crystalsEarned"] as? Number)?.toInt() ?: 0
                    val prevBall = (data["ballId"] as? String).orEmpty().ifBlank { "pearl" }

                    val betterDist = distanceMeters > prevDist
                    val betterCombo = maxCombo > prevCombo ||
                        (maxCombo == prevCombo && comboBonusPoints > prevBonus)
                    if (!betterDist && !betterCombo) {
                        CloudSyncOutcome(uploaded = false, improvedDistance = false, improvedCombo = false)
                    } else {
                        val nextDist = maxOf(prevDist, distanceMeters)
                        val nextCombo = maxOf(prevCombo, maxCombo)
                        val nextBonus = if (maxCombo > prevCombo) {
                            comboBonusPoints
                        } else if (maxCombo == prevCombo) {
                            maxOf(prevBonus, comboBonusPoints)
                        } else {
                            prevBonus
                        }
                        val nextCrystals = if (betterDist) crystalsEarned else prevCrystals
                        val nextBall = if (betterDist) ballId else prevBall
                        transaction.update(
                            docRef,
                            CloudLeaderboardEntry.updatePayload(
                                displayName = displayName,
                                distanceMeters = nextDist,
                                maxCombo = nextCombo,
                                comboBonusPoints = nextBonus,
                                crystalsEarned = nextCrystals,
                                ballId = nextBall,
                            ),
                        )
                        CloudSyncOutcome(
                            uploaded = true,
                            improvedDistance = betterDist,
                            improvedCombo = maxCombo > prevCombo,
                        )
                    }
                }
            }.await()
            Result.success(outcome)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    /**
     * Deletes all cloud leaderboard records owned by the currently signed-in player.
     */
    suspend fun deleteMyEntries(locationId: String? = null): Result<Int> {
        val uid = try {
            requireUserId()
        } catch (e: Exception) {
            return Result.failure(e)
        }
        return try {
            val targetLocations = if (locationId != null) {
                listOf(locationId)
            } else {
                GameLocation.entries.map { it.id }
            }
            var deleted = 0
            targetLocations.forEach { locId ->
                val ref = leaderboardRef.document(CloudLeaderboardEntry.documentIdFor(uid, locId))
                val snap = ref.get().await()
                if (snap.exists()) {
                    ref.delete().await()
                    deleted++
                }
            }
            Result.success(deleted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, COLLECTION_LEADERBOARD)
            Result.failure(e)
        }
    }

    private fun Throwable.unwrapFirestoreException(): FirebaseFirestoreException? {
        var cur: Throwable? = this
        while (cur != null) {
            if (cur is FirebaseFirestoreException) return cur
            cur = cur.cause
        }
        return null
    }

    companion object {
        const val COLLECTION_LEADERBOARD = "leaderboard"
    }
}
