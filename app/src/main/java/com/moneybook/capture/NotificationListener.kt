package com.moneybook.capture

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

/**
 * 支付通知捕获。系统绑定型服务，MIUI 后台清理对它影响远小于普通后台服务。
 */
class NotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // 解析逻辑在数据层就绪后接入
    }
}
