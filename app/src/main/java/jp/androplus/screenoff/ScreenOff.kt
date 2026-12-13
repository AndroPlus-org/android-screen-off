package jp.androplus.screenoff

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import moe.shizuku.server.IShizukuService
import rikka.shizuku.Shizuku
import kotlin.concurrent.thread

/** Shizuku 経由で画面をオフにする処理と、Shizuku の状態確認をまとめたもの */
object ScreenOff {

    enum class Status { READY, NOT_RUNNING, NO_PERMISSION, DENIED, UNSUPPORTED }

    private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
    private const val BINDER_TIMEOUT_MS = 2000L

    private val mainHandler = Handler(Looper.getMainLooper())

    fun status(): Status {
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) return Status.NOT_RUNNING
        if (Shizuku.isPreV11()) return Status.UNSUPPORTED
        return when {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED -> Status.READY
            Shizuku.shouldShowRequestPermissionRationale() -> Status.DENIED
            else -> Status.NO_PERMISSION
        }
    }

    /**
     * Shizuku のバインダーが届くのを待ってから [onResult] をメインスレッドで呼ぶ。
     * アプリのプロセスが起動した直後はバインダーが非同期で届くため、その分を待つ。
     */
    fun awaitBinder(onResult: (alive: Boolean) -> Unit) {
        if (runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            onResult(true)
            return
        }
        var done = false
        lateinit var listener: Shizuku.OnBinderReceivedListener
        val timeout = Runnable {
            if (done) return@Runnable
            done = true
            Shizuku.removeBinderReceivedListener(listener)
            onResult(false)
        }
        listener = Shizuku.OnBinderReceivedListener {
            mainHandler.post {
                if (done) return@post
                done = true
                mainHandler.removeCallbacks(timeout)
                Shizuku.removeBinderReceivedListener(listener)
                onResult(true)
            }
        }
        mainHandler.postDelayed(timeout, BINDER_TIMEOUT_MS)
        Shizuku.addBinderReceivedListenerSticky(listener)
    }

    /**
     * shell 権限で KEYCODE_SLEEP を送り画面をオフにする。
     * 電源ボタンと同じ経路で消灯するため、生体認証による解除はそのまま使える。
     * 結果は [onDone] にメインスレッドで渡す（失敗時は例外を含む）。
     */
    fun turnOff(onDone: (Result<Unit>) -> Unit = {}) {
        thread(name = "screen-off") {
            val result = runCatching {
                val service = IShizukuService.Stub.asInterface(Shizuku.getBinder())
                    ?: error("Shizuku service unavailable")
                val process = service.newProcess(arrayOf("input", "keyevent", "KEYCODE_SLEEP"), null, null)
                try {
                    val code = process.waitFor()
                    check(code == 0) { "input exited with $code" }
                } finally {
                    runCatching { process.inputStream.close() }
                    runCatching { process.errorStream.close() }
                    runCatching { process.outputStream.close() }
                }
            }
            mainHandler.post { onDone(result) }
        }
    }

    fun openShizuku(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: return
        runCatching { context.startActivity(intent) }
    }
}
