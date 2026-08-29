package com.moneybook.widget

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * 下拉通知栏磁贴：比找图标快，适合"刚付完钱顺手记一笔"。
 * 真正的跳转逻辑在实现快捷记账时接上。
 */
class QuickAddTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            label = getString(com.moneybook.R.string.tile_label)
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        // 快捷记账入口在后续任务接入
    }
}
