package com.example.prod.Sockets

import android.util.Log
import io.socket.client.IO
import io.socket.client.Socket

class MonitoringSocketHandler {
    private lateinit var socket: Socket

    constructor()

    fun initSocket(serverUrl: String) {
        try {
            val opts = IO.Options().apply {
                reconnection = true
                reconnectionAttempts = 5
                reconnectionDelay = 1000
                path = "/monitor"   // 👈 Important
            }
            socket = IO.socket(serverUrl, opts) // baseUrl = http://10.0.2.2:3000
        } catch (e: Exception) {
            Log.e("SocketHandler", "Socket init error: ${e.message}")
        }
    }

    fun getSocket(): Socket = socket

    fun establishConnection() {
        socket.connect()
    }

    fun closeConnection() {
        socket.disconnect()
    }
}