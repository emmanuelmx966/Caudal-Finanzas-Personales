package com.caudal.emmanuelmx.data

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    // PRIVACY: no PII (email, uid, provider identity) is written to system logs.
    // Logcat can be captured through bug reports, MDM tooling, or on rooted
    // devices; a personal-finance app must never leak account identifiers there.
    // The error message of a FirestoreException only contains status details,
    // never user identity. The account info that the old payload embedded has no
    // diagnostic value for a connectivity/permission failure and is removed.
    val safeMessage = (rootError.message ?: rootError.toString())
        .filterNot { it.isISOControl() && it != ' ' }
        .take(500)

    val errorInfoJson = JSONObject().apply {
        put("error", safeMessage)
        put("operationType", operationType.value)
        put("path", path)
        put("errorClass", rootError.javaClass.simpleName)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}
