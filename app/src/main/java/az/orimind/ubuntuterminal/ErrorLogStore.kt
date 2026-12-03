package az.orimind.ubuntuterminal

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class ErrorLogStore(context: Context) {
    private val preferences = context.getSharedPreferences("terminal_error_log", Context.MODE_PRIVATE)

    fun load(): List<ErrorEntry> = runCatching {
        val array = JSONArray(preferences.getString(KEY, "[]"))
        buildList {
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                add(
                    ErrorEntry(
                        id = item.optLong("id", System.currentTimeMillis()),
                        command = item.optString("command", "Naməlum"),
                        message = item.optString("message", "Məlumat yoxdur"),
                        exitCode = item.optInt("exitCode", -1),
                        type = item.optString("type", "COMMAND"),
                        timestamp = item.optLong("timestamp", System.currentTimeMillis())
                    )
                )
            }
        }
    }.getOrDefault(emptyList())

    fun save(errors: List<ErrorEntry>) {
        val array = JSONArray()
        errors.takeLast(MAX_ERRORS).forEach { error ->
            array.put(JSONObject().apply {
                put("id", error.id)
                put("command", error.command)
                put("message", error.message)
                put("exitCode", error.exitCode)
                put("type", error.type)
                put("timestamp", error.timestamp)
            })
        }
        preferences.edit().putString(KEY, array.toString()).apply()
    }

    fun appendCrash(throwable: Throwable) {
        val updated = load() + ErrorEntry(
            command = "Android tətbiqi",
            message = throwable.stackTraceToString(),
            exitCode = -1,
            type = "CRASH"
        )
        save(updated)
    }

    private companion object {
        const val KEY = "errors"
        const val MAX_ERRORS = 200
    }
}
