package com.example.myapplication

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/**
 * Drives the installed Tailscale app headlessly via its exported IPNReceiver.
 * Requires a one-time manual VPN-consent approval inside Tailscale first; after
 * that these broadcasts connect/disconnect the tunnel without opening the app.
 */
object TailscaleController {
    private const val PKG            = "com.tailscale.ipn"
    private const val RECEIVER       = "com.tailscale.ipn.IPNReceiver"
    private const val ACTION_CONNECT = "com.tailscale.ipn.CONNECT_VPN"
    private const val ACTION_DISCONN = "com.tailscale.ipn.DISCONNECT_VPN"

    fun isCellular(context: Context): Boolean {
        val cm   = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    fun connect(context: Context)    = send(context, ACTION_CONNECT)
    fun disconnect(context: Context) = send(context, ACTION_DISCONN)

    private fun send(context: Context, action: String) {
        val intent = Intent(action).setClassName(PKG, RECEIVER)
        runCatching { context.sendBroadcast(intent) }
    }
}
