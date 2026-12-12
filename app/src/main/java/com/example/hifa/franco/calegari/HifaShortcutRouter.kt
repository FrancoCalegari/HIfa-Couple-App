package com.example.hifa.franco.calegari

import android.content.Context
import android.content.Intent
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

object HifaShortcutRouter {
    const val ACTION_OPEN_CYCLE = "com.example.hifa.franco.calegari.OPEN_CYCLE"
    const val ACTION_OPEN_NOTITAS = "com.example.hifa.franco.calegari.OPEN_NOTITAS"
    const val ACTION_OPEN_DAYS = "com.example.hifa.franco.calegari.OPEN_DAYS"
    const val EXTRA_TARGET_ROUTE = "hifa_target_route"

    const val ROUTE_CYCLE = "cycle"
    const val ROUTE_NOTITAS = "notitas"
    const val ROUTE_DASHBOARD = "dashboard"

    fun resolveTargetRoute(intent: Intent?): String? {
        if (intent == null) return null
        val fromAction = when (intent.action) {
            ACTION_OPEN_CYCLE -> ROUTE_CYCLE
            ACTION_OPEN_NOTITAS -> ROUTE_NOTITAS
            ACTION_OPEN_DAYS -> ROUTE_DASHBOARD
            else -> null
        }
        if (fromAction != null) return fromAction
        val extra = intent.getStringExtra(EXTRA_TARGET_ROUTE)?.trim()?.lowercase()
        return when (extra) {
            ROUTE_CYCLE, ROUTE_NOTITAS, ROUTE_DASHBOARD -> extra
            else -> null
        }
    }

    fun actionForRoute(route: String): String = when (route) {
        ROUTE_CYCLE -> ACTION_OPEN_CYCLE
        ROUTE_NOTITAS -> ACTION_OPEN_NOTITAS
        else -> ACTION_OPEN_DAYS
    }

    fun createOpenRouteIntent(context: Context, route: String): Intent {
        return Intent(context, MainActivity::class.java).apply {
            action = actionForRoute(route)
            putExtra(EXTRA_TARGET_ROUTE, route)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
    }

    fun canPinShortcuts(context: Context): Boolean =
        ShortcutManagerCompat.isRequestPinShortcutSupported(context)

    fun requestPinShortcut(
        context: Context,
        shortcutId: String,
        shortLabel: String,
        longLabel: String,
        @DrawableRes iconRes: Int,
        route: String
    ): Boolean {
        if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) return false
        val shortcut = ShortcutInfoCompat.Builder(context, shortcutId)
            .setShortLabel(shortLabel)
            .setLongLabel(longLabel)
            .setIcon(IconCompat.createWithResource(context, iconRes))
            .setIntent(createOpenRouteIntent(context, route))
            .build()
        return ShortcutManagerCompat.requestPinShortcut(context, shortcut, null)
    }
}
