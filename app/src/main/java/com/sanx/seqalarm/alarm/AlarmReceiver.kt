package com.sanx.seqalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.sanx.seqalarm.SeqAlarmApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val app = context.applicationContext as SeqAlarmApp
        val isTest = intent.getBooleanExtra(AlarmScheduler.EXTRA_IS_TEST, false)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                app.timerController.onAlarmTriggered(isTest)
                val serviceIntent = Intent(context, AlarmRingingService::class.java).apply {
                    putExtras(intent)
                }
                context.startForegroundService(serviceIntent)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
