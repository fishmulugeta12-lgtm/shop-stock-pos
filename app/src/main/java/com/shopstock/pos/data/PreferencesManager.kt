package com.shopstock.pos.data

import android.content.Context
import android.content.SharedPreferences
import android.util.Base64
import java.security.MessageDigest
import java.security.SecureRandom

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("shop_stock_pos_prefs", Context.MODE_PRIVATE)

    init {
        migrateOldPlainPin()
    }

    // ---------------- Owner PIN (stored as a salted hash, never as plain text) ----------------

    fun hasOwnerPin(): Boolean = prefs.contains(KEY_PIN_HASH)

    fun setOwnerPin(newPin: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hash(saltB64, newPin.trim()))
            .putInt(KEY_FAILS, 0)
            .putLong(KEY_LOCK_UNTIL, 0L)
            .apply()
    }

    /** Seconds the PIN pad stays blocked after too many wrong tries (0 = not blocked). */
    fun lockoutSecondsLeft(): Int {
        val left = prefs.getLong(KEY_LOCK_UNTIL, 0L) - System.currentTimeMillis()
        return if (left > 0) ((left + 999) / 1000).toInt() else 0
    }

    /** Returns true if the PIN is right. Wrong tries are counted; 5 in a row block the PIN pad for 60 s. */
    fun checkOwnerPin(pin: String): Boolean {
        if (lockoutSecondsLeft() > 0) return false
        val salt = prefs.getString(KEY_PIN_SALT, null)
        val stored = prefs.getString(KEY_PIN_HASH, null)
        if (salt == null || stored == null) return false

        val ok = hash(salt, pin.trim()) == stored
        if (ok) {
            prefs.edit().putInt(KEY_FAILS, 0).putLong(KEY_LOCK_UNTIL, 0L).apply()
        } else {
            val fails = prefs.getInt(KEY_FAILS, 0) + 1
            val editor = prefs.edit()
            if (fails >= MAX_FAILS) {
                editor.putInt(KEY_FAILS, 0)
                    .putLong(KEY_LOCK_UNTIL, System.currentTimeMillis() + LOCK_MILLIS)
            } else {
                editor.putInt(KEY_FAILS, fails)
            }
            editor.apply()
        }
        return ok
    }

    private fun hash(saltB64: String, pin: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest((saltB64 + ":" + pin).toByteArray())
        return digest.joinToString("") { "%02x".format(it) }
    }

    /** Version 1 saved the PIN as plain text. Convert it once (the old default 1234 is dropped on purpose). */
    private fun migrateOldPlainPin() {
        val old = prefs.getString(KEY_OLD_PLAIN_PIN, null) ?: return
        if (!prefs.contains(KEY_PIN_HASH) && old != "1234" && old.length >= 4) {
            setOwnerPin(old)
        }
        prefs.edit().remove(KEY_OLD_PLAIN_PIN).apply()
    }

    // ---------------- Backup connection ----------------

    fun getWebAppUrl(): String = prefs.getString("webapp_url", "") ?: ""

    fun setWebAppUrl(url: String) {
        prefs.edit().putString("webapp_url", url.trim()).apply()
    }

    fun getSyncSecret(): String = prefs.getString("sync_secret", "") ?: ""

    fun setSyncSecret(secret: String) {
        prefs.edit().putString("sync_secret", secret.trim()).apply()
    }

    fun getLastSyncTime(): String = prefs.getString("last_sync_time", "Never") ?: "Never"

    fun setLastSyncTime(timestamp: String) {
        prefs.edit().putString("last_sync_time", timestamp).apply()
    }

    // ---------------- Staff names ----------------

    fun getStaffNames(): List<String> {
        val raw = prefs.getString("staff_names", null)
        val list = raw?.split("|")?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        return if (list.isEmpty()) listOf("Helper") else list
    }

    fun setStaffNames(names: List<String>) {
        val clean = names.map { it.trim().replace("|", " ") }.filter { it.isNotEmpty() }.distinct()
        prefs.edit().putString("staff_names", clean.joinToString("|")).apply()
    }

    fun getLastStaff(): String = prefs.getString("last_staff", "") ?: ""

    fun setLastStaff(name: String) {
        prefs.edit().putString("last_staff", name).apply()
    }

    // ---------------- First-run flag ----------------

    fun isSeeded(): Boolean = prefs.getBoolean("seeded", false)

    fun setSeeded() {
        prefs.edit().putBoolean("seeded", true).apply()
    }

    private companion object {
        const val KEY_PIN_HASH = "owner_pin_hash"
        const val KEY_PIN_SALT = "owner_pin_salt"
        const val KEY_OLD_PLAIN_PIN = "owner_pin"
        const val KEY_FAILS = "pin_fails"
        const val KEY_LOCK_UNTIL = "pin_lock_until"
        const val MAX_FAILS = 5
        const val LOCK_MILLIS = 60_000L
    }
}
