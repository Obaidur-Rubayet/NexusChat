package com.example.data

import android.util.Log
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(exception: Exception, operationType: OperationType, path: String?): String {
    // Normal coroutine cancellation when leaving composition or debouncing should not be logged as errors
    val msg = exception.message ?: ""
    if (exception is java.util.concurrent.CancellationException ||
        exception is kotlinx.coroutines.CancellationException ||
        msg.contains("left the composition", ignoreCase = true) ||
        msg.contains("CancellationException", ignoreCase = true) ||
        (msg.contains("coroutine", ignoreCase = true) && msg.contains("cancelled", ignoreCase = true))
    ) {
        return ""
    }

    val operation = operationType.value
    // Do not log user identifiers, emails, or exception text (CWE-532)
    val location = if (path.isNullOrBlank()) "" else " at $path"
    Log.e("FirestoreError", "Firestore error during $operation$location")

    val errorInfoJson = JSONObject().apply {
        put("operationType", operation)
        put("path", path)
    }
    return errorInfoJson.toString()
}
