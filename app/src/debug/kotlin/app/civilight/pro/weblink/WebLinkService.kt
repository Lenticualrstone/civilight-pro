package app.civilight.pro.weblink

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import app.civilight.pro.MainActivity
import app.civilight.pro.R
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 「웹과 연결됨 · 끊기」 알림(확정 시안 `design/qr-wireless/` 알림 줄). 7절 7번. 디버그 빌드만.
 * 포그라운드 서비스(타입 connectedDevice)로 앱을 닫아도 연결([WebLink])이 이어지게 한다.
 * - 데이터 채널이 열리면 [WebLink]가 시작하고(앱이 앞에 있을 때 — Android 12+는 백그라운드에서 시작 못 함),
 *   끊기면 스스로 멈춘다. 알림의 「끊기」 = 연결 끊기, 알림을 누르면 앱.
 * - 조건(공식 문서 확인, artifact research/qr-scanner-and-link-service.md 2절): FOREGROUND_SERVICE ·
 *   FOREGROUND_SERVICE_CONNECTED_DEVICE + 실행 전 조건으로 CHANGE_NETWORK_STATE(일반 권한) 선언. 시간 제한 없음.
 * - 알림 권한(13+)이 없어도 서비스는 돌고 알림 막대에만 안 보인다(작업 관리자에는 보임).
 */
class WebLinkService : Service() {
    private val scope = MainScope()
    private var watch: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val web = WebLink.of(this)
        if (intent?.action == ACTION_DISCONNECT) {
            web.disconnect()
            stop()
            return START_NOT_STICKY
        }
        val status = web.link.status.value
        if (!status.channelOpen) {
            stop()
            return START_NOT_STICKY
        }
        val started = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(status.browser ?: WebLink.DEFAULT_BROWSER), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        }
        if (started.isFailure) {
            Log.w(TAG, "포그라운드 서비스를 시작하지 못했어요", started.exceptionOrNull())
            stopSelf()
            return START_NOT_STICKY
        }
        if (watch == null) watch = scope.launch {
            web.link.status.map { it.channelOpen to it.browser }.distinctUntilChanged().collect { (open, browser) ->
                if (!open) stop()
                else getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(browser ?: WebLink.DEFAULT_BROWSER))
            }
        }
        // 시스템이 프로세스를 죽였다 살리면 연결도 없으므로 다시 띄우지 않는다.
        return START_NOT_STICKY
    }

    private fun stop() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(browser: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) == null) {
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL, "웹 연결", NotificationManager.IMPORTANCE_LOW).apply {
                    description = "웹과 연결된 동안 알림 막대에 보여요. 여기서 끊을 수 있어요."
                    setShowBadge(false)
                },
            )
        }
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val disconnect = PendingIntent.getService(
            this, 1,
            Intent(this, WebLinkService::class.java).setAction(ACTION_DISCONNECT),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_web_link)
            .setContentTitle("웹과 연결됨")
            .setContentText("${browser}에서 고치는 중")
            .setContentIntent(open)
            .addAction(0, "끊기", disconnect)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    companion object {
        private const val TAG = "CivLink"
        private const val CHANNEL = "web-link"
        private const val NOTIFICATION_ID = 7101
        private const val ACTION_DISCONNECT = "app.civilight.pro.weblink.DISCONNECT"

        /** 데이터 채널이 열렸을 때(앱이 앞에 있을 때) 부른다. 백그라운드라 거절되면 알림 없이 연결만 이어진다. */
        fun start(context: Context) {
            runCatching { ContextCompat.startForegroundService(context, Intent(context, WebLinkService::class.java)) }
                .onFailure { Log.w(TAG, "알림 막대 연결을 시작하지 못했어요(앱이 뒤에 있음?)", it) }
        }
    }
}
