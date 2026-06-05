package com.example.prod.Utils
import android.R
import android.content.Context
import com.example.prod.Models.User
import com.google.gson.Gson

class PrefsHelper {
    private  val PREFS_NAME = "SECURE_CALLING"
    private  val KEY_USER = "user"

    private  val KEY_CALLER = "CALLER"
    private  val KEY_CALLEE = "CALLEE"
    private  val KEY_ROOM = "ROOM_KEY"

    private val gson = Gson()
    public fun  getUserName(context: Context):String?{
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString("username", null)

    }
    fun saveUser(context: Context, user: User) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = gson.toJson(user)
        prefs.edit().putString(KEY_USER, json).apply()
    }

    fun saveCallAttributes(context: Context, caller: String, callee: String, chatroomKey: String) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit()
            .putString(KEY_CALLER, caller)
            .putString(KEY_CALLEE, callee)
            .putString(KEY_ROOM, chatroomKey)
            .apply() // ✅ commit changes
    }

    fun getCaller(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CALLER, null)
    }

    fun getCallee(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_CALLEE, null)
    }

    fun getRoomKey(context: Context): String? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_ROOM, null)
    }



    fun getUser(context: Context): User? {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY_USER, null)
        return json?.let { gson.fromJson(it, User::class.java) }
    }

    fun clearUser(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().remove(KEY_USER).apply()
    }
}
