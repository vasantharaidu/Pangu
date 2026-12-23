package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R
import com.example.domain.accounting.PaiseFormatter

/**
 * Lightweight native home-screen widget displaying the user's net Pangu balance
 * ("Who owes you" / "You owe") and a one-tap "+ Add" shortcut into the app.
 */
class PanguBalanceWidget : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        appWidgetIds.forEach { widgetId ->
            updateWidget(context, appWidgetManager, widgetId)
        }
    }

    companion object {
        private const val PREFS_NAME = "pangu_widget_data"
        private const val KEY_NET_PAISE = "net_paise"
        private const val KEY_GROUPS_COUNT = "groups_count"
        private const val KEY_UPDATED_LABEL = "updated_label"

        fun updateSnapshot(
            context: Context,
            netPaise: Long,
            groupsCount: Int
        ) {
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit()
                .putLong(KEY_NET_PAISE, netPaise)
                .putInt(KEY_GROUPS_COUNT, groupsCount)
                .putString(KEY_UPDATED_LABEL, "$groupsCount active group${if (groupsCount == 1) "" else "s"}")
                .apply()

            runCatching {
                val manager = AppWidgetManager.getInstance(context.applicationContext) ?: return@runCatching
                val ids = manager.getAppWidgetIds(ComponentName(context.applicationContext, PanguBalanceWidget::class.java))
                ids.forEach { id -> updateWidget(context.applicationContext, manager, id) }
            }
        }

        private fun updateWidget(
            context: Context,
            appWidgetManager: AppWidgetManager,
            widgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val netPaise = prefs.getLong(KEY_NET_PAISE, 0L)
            val groupsCount = prefs.getInt(KEY_GROUPS_COUNT, 0)
            val groupsLabel = prefs.getString(KEY_UPDATED_LABEL, null)
                ?: if (groupsCount == 0) "Tap to open Pangu" else "$groupsCount active groups"

            val statusLabel = when {
                groupsCount == 0 -> "Welcome to Pangu"
                netPaise > 0L -> "You're owed"
                netPaise < 0L -> "You owe"
                else -> "All settled up"
            }
            val amountText = when {
                groupsCount == 0 -> "₹0.00"
                else -> PaiseFormatter.formatInr(kotlin.math.abs(netPaise))
            }
            val amountColor = when {
                netPaise > 0L -> 0xFF34D399.toInt()
                netPaise < 0L -> 0xFFF87171.toInt()
                else -> 0xFFF8FAFC.toInt()
            }

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPending = PendingIntent.getActivity(
                context,
                widgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val quickAddIntent = Intent(Intent.ACTION_VIEW, Uri.parse("pangu://quick-add"), context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val addPending = PendingIntent.getActivity(
                context,
                widgetId + 500,
                quickAddIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val views = RemoteViews(context.packageName, R.layout.widget_pangu_balance).apply {
                setTextViewText(R.id.widget_status_label, statusLabel)
                setTextViewText(R.id.widget_amount_text, amountText)
                setTextColor(R.id.widget_amount_text, amountColor)
                setTextViewText(R.id.widget_groups_label, groupsLabel)
                setOnClickPendingIntent(R.id.widget_root, openPending)
                setOnClickPendingIntent(R.id.widget_add_button, addPending)
            }
            appWidgetManager.updateAppWidget(widgetId, views)
        }
    }
}
