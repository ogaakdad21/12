package com.rsvx7.vfmitm

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.IBinder

class ProxyService : Service() {
    private var proxy: MitmProxy? = null

    override fun onBind(i: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("vf", "VfMitm", NotificationManager.IMPORTANCE_LOW)
        )
        val n = android.app.Notification.Builder(this, "vf")
            .setContentTitle("VfMitm يعمل")
            .setSmallIcon(R.drawable.ic_notif)
            .build()
        startForeground(1, n)
    }

    override fun onStartCommand(i: Intent?, f: Int, s: Int): Int {
        if (proxy == null) {
            CaStore.init(java.io.File(filesDir, "ca"))
            proxy = MitmProxy().also { it.start() }
            val uid = android.os.Process.myUid()
            RootUtil.exec(
                "iptables -t nat -A OUTPUT -p tcp --dport 443 -m owner ! --uid-owner $uid -j REDIRECT --to-port 8080"
            )
        }
        return START_STICKY
    }

    override fun onDestroy() {
        val uid = android.os.Process.myUid()
        RootUtil.exec(
            "iptables -t nat -D OUTPUT -p tcp --dport 443 -m owner ! --uid-owner $uid -j REDIRECT --to-port 8080"
        )
        proxy?.stop()
        proxy = null
        super.onDestroy()
    }
}