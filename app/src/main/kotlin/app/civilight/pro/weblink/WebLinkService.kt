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
 * 웹에서 편집하는 동안의 알림. 「연결 끊기」가 있고, 누르면 앱으로 간다.
 * 포그라운드 서비스(타입 connectedDevice)로 앱을 닫아도 연결([WebLink])이 이어지게 한다.
 * - 데이터 채널이 열리면 [WebLink]가 시작하고(앱이 앞에 있을 때 — Android 12+는 백그라운드에서 시작 못 함), 끊기면 스스로 멈춘다.
 * - 조건(공식 문서 확인, artifact research/qr-scanner-and-link-service.md 2절): FOREGROUND_SERVICE ·
 *   FOREGROUND_SERVICE_CONNECTED_DEVICE + 실행 전 조건으로 CHANGE_NETWORK_STATE(일반 권한) 선언. 시간 제한 없음.
 * - 알림 권한(13+)이 없어도 서비스는 돌고 알림만 안 보인다(작업 관리자에는 보임).
 */
class WebLinkService : Service() {
    private val scope = MainScope()
    private var watch: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val web = WebLink.of(this)
        if (intent?.action == ACTION_DISCONNECT) {
            web.flow.disconnect()
            stop()
            return START_NOT_STICKY
        }
        val status = web.status.value
        val started = runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification(status.browser), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        }
        if (started.isFailure) {
            Log.w(TAG, "포그라운드 서비스를 시작하지 못함", started.exceptionOrNull())
            stopSelf()
            return START_NOT_STICKY
        }
        // 뜨기 전에 이미 끊겼으면 그만둔다. 알림을 한 번 올린 뒤에 멈춰야 한다(안 올리고 멈추면 시스템이 앱을 죽인다).
        if (!status.channelOpen) {
            stop()
            return START_NOT_STICKY
        }
        if (watch == null) watch = scope.launch {
            web.status.map { it.channelOpen to it.browser }.distinctUntilChanged().collect { (open, browser) ->
                if (!open) stop()
                else getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, notification(browser))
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

    private fun notification(browser: String?): Notification {
        // 이미 있는 채널이면 이름과 설명만 새로 바뀐다.
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "웹 연결", NotificationManager.IMPORTANCE_LOW).apply {
                description = "웹에서 편집하는 동안 표시 · 여기서 연결 끊기"
                setShowBadge(false)
            },
        )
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
            .setContentTitle("웹에서 편집 중")
            .setContentText("${browserName(browser)} · 이 기기에서는 읽기 전용")
            .setContentIntent(open)
            .addAction(0, "연결 끊기", disconnect)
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
                .onFailure { Log.w(TAG, "알림을 띄우지 못함(앱이 뒤에 있음?)", it) }
        }
    }
}
