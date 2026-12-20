package com.shopstock.pos.data

import android.content.Context
import android.content.SharedPreferences

class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("shop_stock_pos_prefs", Context.MODE_PRIVATE)

    fun getOwnerPin(): String = prefs.getString("owner_pin", "1234") ?: "1234"

    fun setOwnerPin(newPin: String) {
        prefs.edit().putString("owner_pin", newPin.trim()).apply()
    }

    fun isDefaultPin(): Boolean = getOwnerPin() == "1234"

    fun getWebAppUrl(): String = prefs.getString("webapp_url", "") ?: ""

    fun setWebAppUrl(url: String) {
        prefs.edit().putString("webapp_url", url.trim()).apply()
    }

    fun getLastSyncTime(): String = prefs.getString("last_sync_time", "Never") ?: "Never"

    fun setLastSyncTime(timestamp: String) {
        prefs.edit().putString("last_sync_time", timestamp).apply()
    }
}
