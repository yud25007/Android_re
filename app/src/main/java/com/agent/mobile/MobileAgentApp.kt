package com.agent.mobile

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager

class MobileAgentApp : Application() {
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_RUNNING, "Agent 运行中", NotificationManager.IMPORTANCE_LOW)
        )
    }

    companion object {
        const val CHANNEL_RUNNING = "agent_running"
    }
}
