package com.example.prod.Utils

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import com.example.prod.Controllers.Chat.PresenceHandler

// 🔥 Callback typealias for cleaner usage
typealias OnNetworkChangeListener = (Boolean) -> Unit

object NetworkHandler {

    private var connectivityManager: ConnectivityManager? = null
    private var callbackRegistered = false
    private var isConnected: Boolean = false   // 🔥 global state

    private val listeners = mutableSetOf<OnNetworkChangeListener>()

    /**
     * Initialize network monitoring (call once, e.g., in Application or MainActivity)
     */
    fun init(context: Context) {
        connectivityManager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

        // Set initial state
        isConnected = checkSystemState(context)

        if (!callbackRegistered) {
            val networkCallback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    Log.d("NetworkHandler", "✅ Network available")
                    updateState(true)
                }

                override fun onLost(network: Network) {
                    Log.d("NetworkHandler", "❌ Network lost")
                    updateState(false)
                }
            }

            connectivityManager?.registerDefaultNetworkCallback(networkCallback)
            callbackRegistered = true
        }
    }

    /**
     * Get current connection state
     */
    fun getState(): Boolean = isConnected

    /**
     * Add listener for state changes
     */
    fun addListener(listener: OnNetworkChangeListener) {
        listeners.add(listener)
        // Fire immediately with current state
        listener(isConnected)
    }

    /**
     * Remove listener
     */
    fun removeListener(listener: OnNetworkChangeListener) {
        listeners.remove(listener)
    }

    /**
     * Internal: Update state and notify listeners
     */
    private fun updateState(connected: Boolean) {
        if (isConnected != connected) {
            isConnected = connected

            // Update presence if initialized
            if (PresenceHandler.isInitialized()) {
                if (connected) PresenceHandler.goOnline() else PresenceHandler.goOffline()
            }

            // Notify listeners
            listeners.forEach { it(isConnected) }
        }
    }

    /**
     * Internal: Check system connectivity state
     */
    private fun checkSystemState(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}


//usage

//// Check current state anywhere
//if (NetworkHandler.getState()) {
//    Log.d("App", "We are online")
//} else {
//    Log.d("App", "We are offline")
//}
//
//// Subscribe to changes
//NetworkHandler.addListener { isOnline ->
//    if (isOnline) {
//        Log.d("App", "✅ Internet connected")
//    } else {
//        Log.d("App", "❌ Internet disconnected")
//    }
//}
//
//// Remove listener (e.g., in onDestroy)
//NetworkHandler.removeListener(myListener)