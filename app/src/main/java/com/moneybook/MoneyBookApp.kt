package com.moneybook

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context

class MoneyBookApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    /** 确认记账的通知渠道。刻意不出声、不振动，避免支付完被吵一次。 */
    private fun createChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val confirm = NotificationChannel(
            CHANNEL_CONFIRM,
            getString(R.string.channel_confirm_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.channel_confirm_desc)
            setSound(null, null)
            enableVibration(false)
        }

        val budget = NotificationChannel(
            CHANNEL_BUDGET,
            getString(R.string.channel_budget_name),
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = getString(R.string.channel_budget_desc)
        }

        nm.createNotificationChannels(listOf(confirm, budget))
    }

    companion object {
        const val CHANNEL_CONFIRM = "capture_confirm"
        const val CHANNEL_BUDGET = "budget_alert"
    }
}
