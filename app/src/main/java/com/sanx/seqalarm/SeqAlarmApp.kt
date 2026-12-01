package com.sanx.seqalarm

import android.app.Application
import com.sanx.seqalarm.alarm.AlarmScheduler
import com.sanx.seqalarm.alarm.NotificationChannels
import com.sanx.seqalarm.data.AppRepository
import com.sanx.seqalarm.domain.TimerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SeqAlarmApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var repository: AppRepository
        private set

    lateinit var alarmScheduler: AlarmScheduler
        private set

    lateinit var timerController: TimerController
        private set

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.ensureCreated(this)
        repository = AppRepository(this)
        alarmScheduler = AlarmScheduler(this)
        timerController = TimerController(this, repository, alarmScheduler)

        appScope.launch {
            repository.ensureInitialized()
        }
    }
}
