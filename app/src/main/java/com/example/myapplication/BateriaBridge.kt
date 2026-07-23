package com.example.myapplication

import android.content.Context
import android.content.Intent

/**
 * Signals the Bateria app (persistent foreground service) to run the Tailscale
 * disconnect on our behalf. A backgrounded Activity is frozen/killed before a
 * delayed timer fires, so Bateria owns the grace timer + DISCONNECT instead.
 */
object BateriaBridge {
    private const val PKG      = "com.example.bateria"
    private const val RECEIVER = "com.example.bateria.VpnControlReceiver"
    const val ACTION_FOREGROUND = "com.example.bateria.VPN_APP_FOREGROUND"
    const val ACTION_BACKGROUND = "com.example.bateria.VPN_APP_BACKGROUND"

    fun signalForeground(context: Context) = send(context, ACTION_FOREGROUND)
    fun signalBackground(context: Context) = send(context, ACTION_BACKGROUND)

    private fun send(context: Context, action: String) {
        val intent = Intent(action).setClassName(PKG, RECEIVER)
        runCatching { context.sendBroadcast(intent) }
    }
}
