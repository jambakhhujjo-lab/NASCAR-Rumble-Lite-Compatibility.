package com.nascar.rumble

import android.content.Context
import java.security.MessageDigest

/**
 * Per-game physical controller overrides. Empty profiles intentionally fall back
 * to MainActivity's known baseline mapping so an untouched profile never changes
 * the existing JK02 behavior.
 */
class ControllerMappingStore(context: Context) {
    private val prefs = context.getSharedPreferences("controller_mapping_profiles", Context.MODE_PRIVATE)

    fun profileFor(gameIdentity: String?): String {
        if (gameIdentity.isNullOrBlank()) return "default"
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(gameIdentity.toByteArray(Charsets.UTF_8))
            .take(8)
            .joinToString("") { "%02x".format(it) }
        return "game_$digest"
    }

    private fun key(profile: String, keyCode: Int) = "key_${profile}_$keyCode"

    fun resolveKey(profile: String, keyCode: Int): String? =
        prefs.getString(key(profile, keyCode), null)

    fun bindKey(profile: String, keyCode: Int, action: String) {
        prefs.edit().putString(key(profile, keyCode), action).apply()
    }

    fun overrides(profile: String): Map<Int, String> {
        val prefix = "key_${profile}_"
        return prefs.all.entries.mapNotNull { (key, value) ->
            if (!key.startsWith(prefix) || value !is String) null
            else key.removePrefix(prefix).toIntOrNull()?.let { it to value }
        }.toMap()
    }

    fun reset(profile: String) {
        val prefix = "key_${profile}_"
        val editor = prefs.edit()
        prefs.all.keys.filter { it.startsWith(prefix) }.forEach { editor.remove(it) }
        editor.remove("right_enabled_$profile")
            .remove("right_deadzone_$profile")
            .remove("right_down_$profile")
            .apply()
    }

    fun rightEnabled(profile: String) = prefs.getBoolean("right_enabled_$profile", false)
    fun setRightEnabled(profile: String, enabled: Boolean) {
        prefs.edit().putBoolean("right_enabled_$profile", enabled).apply()
    }

    fun rightDeadzone(profile: String) =
        prefs.getInt("right_deadzone_$profile", 20).coerceIn(5, 45) / 100f

    fun setRightDeadzone(profile: String, percent: Int) {
        prefs.edit().putInt("right_deadzone_$profile", percent.coerceIn(5, 45)).apply()
    }

    fun rightDownAction(profile: String) =
        prefs.getString("right_down_$profile", "Y") ?: "Y"

    fun setRightDownAction(profile: String, action: String) {
        prefs.edit().putString("right_down_$profile", action).apply()
    }
}
