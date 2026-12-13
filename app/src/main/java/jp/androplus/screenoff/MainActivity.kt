package jp.androplus.screenoff

import android.app.Activity
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import rikka.shizuku.Shizuku

/** ランチャーから開くと画面をオフにしてすぐ閉じる。Shizuku の権限要求もここで行う */
class MainActivity : Activity() {

    private val permissionListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode != REQUEST_CODE) return@OnRequestPermissionResultListener
        if (grantResult == PackageManager.PERMISSION_GRANTED) {
            turnOffAndFinish()
        } else {
            toast(R.string.msg_permission_denied)
            finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Shizuku.addRequestPermissionResultListener(permissionListener)
        ScreenOff.awaitBinder { alive ->
            if (isFinishing || isDestroyed) return@awaitBinder
            if (alive) proceed() else {
                toast(R.string.msg_shizuku_not_running)
                ScreenOff.openShizuku(this)
                finish()
            }
        }
    }

    private fun proceed() {
        when (ScreenOff.status()) {
            ScreenOff.Status.READY -> turnOffAndFinish()
            ScreenOff.Status.NO_PERMISSION -> Shizuku.requestPermission(REQUEST_CODE)
            ScreenOff.Status.DENIED -> {
                toast(R.string.msg_permission_denied)
                ScreenOff.openShizuku(this)
                finish()
            }
            ScreenOff.Status.UNSUPPORTED -> {
                toast(R.string.msg_shizuku_unsupported)
                finish()
            }
            ScreenOff.Status.NOT_RUNNING -> {
                toast(R.string.msg_shizuku_not_running)
                ScreenOff.openShizuku(this)
                finish()
            }
        }
    }

    private fun turnOffAndFinish() {
        ScreenOff.turnOff { result ->
            result.onFailure { toast(getString(R.string.msg_failed, it.message)) }
            finish()
        }
    }

    override fun finish() {
        super.finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(permissionListener)
        super.onDestroy()
    }

    private fun toast(resId: Int) = toast(getString(resId))
    private fun toast(text: String) = Toast.makeText(applicationContext, text, Toast.LENGTH_LONG).show()

    companion object {
        private const val REQUEST_CODE = 1
    }
}
