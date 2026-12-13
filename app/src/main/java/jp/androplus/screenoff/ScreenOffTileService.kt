package jp.androplus.screenoff

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast

/** クイック設定タイル。タップすると画面をオフにする */
class ScreenOffTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        super.onClick()
        ScreenOff.awaitBinder { alive ->
            if (alive && ScreenOff.status() == ScreenOff.Status.READY) {
                ScreenOff.turnOff { result ->
                    result.onFailure {
                        Toast.makeText(applicationContext, getString(R.string.msg_failed, it.message), Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                // Shizuku 未起動・権限未許可のときはアクティビティ側で案内・権限要求する
                launchActivity()
            }
        }
    }

    private fun launchActivity() {
        val intent = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pending = PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
            startActivityAndCollapse(pending)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}
