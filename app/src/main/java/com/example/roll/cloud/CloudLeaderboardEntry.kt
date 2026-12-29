package com.example.roll.cloud

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Firestore document model for shared cloud leaderboard records stored at /leaderboard/{uid}_{locationId}.
 * Contains zero PII (no email, phone, or address).
 */
@Keep
@IgnoreExtraProperties
data class CloudLeaderboardEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "Roller",
    val locationId: String = "nordic",
    val distanceMeters: Int = 0,
    val maxCombo: Int = 0,
    val comboBonusPoints: Int = 0,
    val crystalsEarned: Int = 0,
    val ballId: String = "pearl",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val updatedAtMillis: Long
        get() = updatedAt?.toDate()?.time ?: createdAt?.toDate()?.time ?: 0L

    companion object {
        fun documentIdFor(userId: String, locationId: String): String = "${userId}_${locationId}"

        /**
         * Safely reads a Firestore snapshot with ESTIMATE server timestamps and Number coercion.
         */
        fun fromSnapshot(doc: DocumentSnapshot): CloudLeaderboardEntry? {
            val data = doc.getData(DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) ?: return null
            val userId = data["userId"] as? String ?: return null
            val locationId = data["locationId"] as? String ?: return null
            return CloudLeaderboardEntry(
                id = doc.id,
                userId = userId,
                displayName = sanitizePublicDisplayName(data["displayName"] as? String),
                locationId = locationId,
                distanceMeters = ((data["distanceMeters"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                maxCombo = ((data["maxCombo"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                comboBonusPoints = ((data["comboBonusPoints"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                crystalsEarned = ((data["crystalsEarned"] as? Number)?.toInt() ?: 0).coerceAtLeast(0),
                ballId = (data["ballId"] as? String)?.take(32).orEmpty().ifBlank { "pearl" },
                createdAt = data["createdAt"] as? Timestamp,
                updatedAt = data["updatedAt"] as? Timestamp,
            )
        }

        /**
         * Builds a strictly valid creation payload matching firestore.rules (no id field, no nulls).
         */
        fun createPayload(
            userId: String,
            displayName: String,
            locationId: String,
            distanceMeters: Int,
            maxCombo: Int,
            comboBonusPoints: Int,
            crystalsEarned: Int,
            ballId: String,
        ): Map<String, Any> = mapOf(
            "userId" to userId,
            "displayName" to sanitizePublicDisplayName(displayName),
            "locationId" to locationId,
            "distanceMeters" to distanceMeters.coerceIn(0, 100_000),
            "maxCombo" to maxCombo.coerceIn(0, 1_000),
            "comboBonusPoints" to comboBonusPoints.coerceIn(0, 1_000_000),
            "crystalsEarned" to crystalsEarned.coerceIn(0, 100_000),
            "ballId" to ballId.take(32).ifBlank { "pearl" },
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp(),
        )

        /**
         * Builds a strictly valid update payload omitting immutable fields (userId, locationId, createdAt).
         */
        fun updatePayload(
            displayName: String,
            distanceMeters: Int,
            maxCombo: Int,
            comboBonusPoints: Int,
            crystalsEarned: Int,
            ballId: String,
        ): Map<String, Any> = mapOf(
            "displayName" to sanitizePublicDisplayName(displayName),
            "distanceMeters" to distanceMeters.coerceIn(0, 100_000),
            "maxCombo" to maxCombo.coerceIn(0, 1_000),
            "comboBonusPoints" to comboBonusPoints.coerceIn(0, 1_000_000),
            "crystalsEarned" to crystalsEarned.coerceIn(0, 100_000),
            "ballId" to ballId.take(32).ifBlank { "pearl" },
            "updatedAt" to FieldValue.serverTimestamp(),
        )
    }
}
