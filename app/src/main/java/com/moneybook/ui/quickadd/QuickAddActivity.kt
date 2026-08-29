package com.moneybook.ui.quickadd

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.Text
import com.moneybook.ui.theme.MoneyBookTheme

/**
 * 半透明快速记账页。通知点击 / 磁贴 / 小组件都落到这里。
 */
class QuickAddActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MoneyBookTheme {
                Text("快速记账")
            }
        }
    }
}
