package com.example.prod

import android.annotation.SuppressLint
import android.content.Context

@SuppressLint("StaticFieldLeak")
object SocketConfig {
    private lateinit var context: Context

    var BASE_URL: String
        get() {
            // Try shared prefs first
            val sharedPrefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            return sharedPrefs.getString("server_address", null)
                ?: context.getString(R.string.BASE_SERVER_URL) // fallback to string resource
        }
        set(value) {
            // Optionally store to shared prefs
            val sharedPrefs = context.getSharedPreferences("app_settings", Context.MODE_PRIVATE)
            sharedPrefs.edit().putString("server_address", value).apply()
        }

    const val MESSAGING_PATH = "/messaging"

    fun init(ctx: Context) {
        context = ctx.applicationContext
    }
}