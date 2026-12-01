package com.sanx.seqalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sanx.seqalarm.SeqAlarmApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as SeqAlarmApp
        CoroutineScope(Dispatchers.IO).launch {
            try {
                NotificationChannels.ensureCreated(context)
                app.timerController.restoreAfterSystemEvent()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
