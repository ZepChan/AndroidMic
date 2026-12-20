package io.github.teamclouday.androidMic.domain.service

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

// Accessed only on the service handler thread.
internal class ConnectionLog(context: Context) {
    private val store = context.getSharedPreferences("connection-log", Context.MODE_PRIVATE)
    private val events = ArrayDeque<JSONObject>()

    init {
        runCatching {
            val saved = JSONArray(store.getString("events", "[]"))
            for (i in 0 until minOf(saved.length(), MAX_EVENTS)) events.addLast(saved.getJSONObject(i))
        }.onFailure { Log.w("ConnectionLog", "Could not restore connection log", it) }
    }

    fun snapshot() = JSONArray(events.toList()).toString()

    fun clear() {
        events.clear()
        store.edit { remove("events") }
    }

    fun append(message: String, phase: SessionPhase?): String {
        val kind = when (phase) {
            SessionPhase.Failed -> "错误"
            SessionPhase.Reconnecting -> "警告"
            else -> "信息"
        }
        events.addFirst(JSONObject().put("time", System.currentTimeMillis())
            .put("kind", kind).put("message", message))
        while (events.size > MAX_EVENTS) events.removeLast()
        val json = snapshot()
        store.edit { putString("events", json) }
        return json
    }

    private companion object { const val MAX_EVENTS = 100 }
}
