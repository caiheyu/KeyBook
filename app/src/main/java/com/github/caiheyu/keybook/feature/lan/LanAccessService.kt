package com.github.caiheyu.keybook.feature.lan

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.github.caiheyu.keybook.MainActivity
import com.github.caiheyu.keybook.R
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class LanAccessService : Service() {
    @Inject
    lateinit var controller: LanAccessController

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                controller.stopInternalAsync()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                val initialNotification = buildNotification(controller.state.value)
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    initialNotification,
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                    } else 0,
                )
                controller.startFromService { updated ->
                    updateNotification(updated)
                }
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    override fun onDestroy() {
        controller.stopInternalAsync()
        super.onDestroy()
    }

    private fun updateNotification(state: LanServerUiState) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.notify(NOTIFICATION_ID, buildNotification(state))
    }

    private fun buildNotification(state: LanServerUiState): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LanAccessService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val contentText = when (state.status) {
            LanServerStatus.RUNNING -> state.accessUrl ?: "服务运行中"
            LanServerStatus.WAITING_WIFI -> "等待连接 Wi-Fi 后自动开启…"
            LanServerStatus.ERROR -> state.errorMessage ?: "局域网服务异常"
            LanServerStatus.STOPPED -> "局域网服务已停止"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("KeyBook 局域网访问运行中")
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "停止", stopIntent)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            "局域网访问服务",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "开启局域网桌面访问时保持服务运行并显示访问地址"
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        const val ACTION_START = "com.github.caiheyu.keybook.lan.START"
        const val ACTION_STOP = "com.github.caiheyu.keybook.lan.STOP"
        private const val CHANNEL_ID = "keybook_lan_access"
        private const val NOTIFICATION_ID = 2048
    }
}
