package com.example.roll.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

/**
 * Structured Firestore error reporter logging operation context, auth state, and error code
 * to Logcat without exposing sensitive tokens or PII.
 */
fun handleFirestoreError(
    error: Throwable,
    operationType: OperationType,
    path: String,
) {
    val auth = try {
        Firebase.auth
    } catch (_: Exception) {
        null
    }
    val user = auth?.currentUser
    val code = (error as? FirebaseFirestoreException)?.code?.name ?: "UNKNOWN"
    val json = JSONObject().apply {
        put("error", error.message ?: error.javaClass.simpleName)
        put("code", code)
        put("operationType", operationType.name)
        put("path", path)
        put(
            "authInfo",
            JSONObject().apply {
                put("signedIn", user != null)
                put("userId", user?.uid ?: "")
                put("providerCount", user?.providerData?.size ?: 0)
            },
        )
    }
    Log.e("FirestoreError", json.toString(), error)
}
