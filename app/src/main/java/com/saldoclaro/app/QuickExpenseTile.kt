package com.saldoclaro.app

import android.app.Activity
import android.app.PendingIntent
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.saldoclaro.ui.R as Strings

class QuickExpenseTile : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            label = localizedContext(this@QuickExpenseTile).getString(Strings.string.quick_expense)
            state = Tile.STATE_ACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        if (isLocked) unlockAndRun { openExpense() } else openExpense()
    }

    private fun openExpense() {
        val target = Intent(this, QuickExpenseActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, target, PendingIntent.FLAG_IMMUTABLE))
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(target)
        }
    }
}

internal fun Activity.requestQuickExpenseTile(label: String) {
    if (Build.VERSION.SDK_INT >= 33) {
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, QuickExpenseTile::class.java), label,
            Icon.createWithResource(this, R.drawable.ic_quick_expense), mainExecutor,
        ) { }
    }
}
