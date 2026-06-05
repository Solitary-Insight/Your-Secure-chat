package com.example.prod

import android.app.Application
import android.content.Context
import android.util.Log
import com.example.prod.Controllers.CallManager
import com.example.prod.Controllers.Chat.PresenceHandler

class ApplicationController : Application() {

    companion object {
        private lateinit var instance: ApplicationController

        fun appContext(): Context = instance.applicationContext

        /**
         * Initialize session after successful login
         */
        fun login(username: String) {
            Log.d("AppController", "🔑 Logging in as $username")

            // Init presence tracking
            PresenceHandler.init(username)

            // Init call handling (with notifications)
            CallManager.init(appContext(), username)
        }

        /**
         * Cleanup on logout
         */
        fun logout() {
            Log.d("AppController", "🚪 Logging out user")

            PresenceHandler.goOffline()
            CallManager.logout(appContext())
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        Log.d("AppController", "✅ AppController initialized")
    }
}
