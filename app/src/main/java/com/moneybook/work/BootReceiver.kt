package com.moneybook.work

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** 开机 / 升级后重建预算提醒的定时任务。 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // WorkManager 调度在预算模块就绪后接入
    }
}
