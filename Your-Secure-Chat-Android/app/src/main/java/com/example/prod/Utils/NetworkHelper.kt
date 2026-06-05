package com.example.prod.Utils


import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import pub.devrel.easypermissions.EasyPermissions

object NetworkHelper {
    fun hasInternetPermission(context: Context): Boolean {
        return EasyPermissions.hasPermissions(context, android.Manifest.permission.INTERNET)
    }

    fun isConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }
}