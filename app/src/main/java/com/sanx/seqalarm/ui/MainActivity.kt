package com.sanx.seqalarm.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.sanx.seqalarm.SeqAlarmApp
import com.sanx.seqalarm.alarm.AlarmScheduler
import com.sanx.seqalarm.alarm.PermissionHelper
import com.sanx.seqalarm.data.AppRepository
import com.sanx.seqalarm.data.BuiltInTemplates
import com.sanx.seqalarm.widget.SeqAlarmGlanceWidget
import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.AppSettings
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.model.RunStatus
import com.sanx.seqalarm.ui.theme.SeqAlarmTheme
import kotlinx.coroutines.launch
import java.util.UUID

private enum class AppRoute {
    MAIN,
    EDITOR,
    SETTINGS
}

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* refreshed on resume */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        handleIncomingIntent(intent)

        val app = application as SeqAlarmApp
        val repository = app.repository
        val controller = app.timerController
        val scheduler = app.alarmScheduler

        setContent {
            val plans by repository.plansFlow.collectAsState(initial = listOf(AppRepository.createDefaultPlan()))
            val selectedPlanId by repository.selectedPlanIdFlow.collectAsState(initial = "")
            val runState by repository.runStateFlow.collectAsState(initial = ActiveRunState())
            val settings by repository.settingsFlow.collectAsState(initial = AppSettings())

            val scope = rememberCoroutineScope()
            var route by remember { mutableStateOf(AppRoute.MAIN) }
            var editingPlan by remember { mutableStateOf<ReminderPlan?>(null) }
            var showPlansSheet by remember { mutableStateOf(false) }

            val lifecycleOwner = LocalLifecycleOwner.current
            var hasMissingPermission by remember {
                mutableStateOf(!PermissionHelper.checkStatus(this).allCoreGranted)
            }
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        hasMissingPermission = !PermissionHelper.checkStatus(this@MainActivity).allCoreGranted
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val activePlan = remember(plans, selectedPlanId, runState) {
                if (runState.status != RunStatus.IDLE && runState.planId.isNotBlank()) {
                    plans.find { it.id == runState.planId } ?: plans.first()
                } else {
                    plans.find { it.id == selectedPlanId } ?: plans.first()
                }
            }

            SeqAlarmTheme(
                themeStyle = settings.themeStyle,
                appearanceMode = settings.appearanceMode
            ) {
                when (route) {
                    AppRoute.MAIN -> {
                        MainScreen(
                            plan = activePlan,
                            runState = runState,
                            settings = settings,
                            hasMissingPermission = hasMissingPermission,
                            onOpenPlans = { showPlansSheet = true },
                            onEditCurrentPlan = {
                                editingPlan = activePlan
                                route = AppRoute.EDITOR
                            },
                            onOpenSettings = { route = AppRoute.SETTINGS },
                            onStart = { scope.launch { controller.startPlan(activePlan.id) } },
                            onPause = { scope.launch { controller.pauseCurrentStep() } },
                            onResume = { scope.launch { controller.resumeCurrentStep() } },
                            onExtend5m = { scope.launch { controller.extendCurrentStep(5 * 60_000L) } },
                            onSkip = { scope.launch { controller.skipCurrentStep() } },
                            onAcknowledge = { scope.launch { controller.acknowledgeAlarm() } },
                            onContinueNext = { scope.launch { controller.continueNextStep() } },
                            onCancelRun = { scope.launch { controller.cancelRun() } }
                        )
                    }

                    AppRoute.EDITOR -> {
                        PlanEditorScreen(
                            initialPlan = editingPlan,
                            onBack = { route = AppRoute.MAIN },
                            onSave = { saved ->
                                scope.launch {
                                    repository.savePlan(saved)
                                    route = AppRoute.MAIN
                                }
                            }
                        )
                    }

                    AppRoute.SETTINGS -> {
                        SettingsScreen(
                            settings = settings,
                            onUpdateSettings = { transform ->
                                scope.launch {
                                    repository.updateSettings(transform)
                                    controller.syncAntiForgetWithSettings()
                                }
                            },
                            onScheduleTestAlarm = { scheduler.scheduleTestAlarm() },
                            onRequestPostNotification = { requestNotificationPermissionIfNeeded() },
                            onBack = { route = AppRoute.MAIN }
                        )
                    }
                }

                if (showPlansSheet) {
                    PlansSheet(
                        plans = plans,
                        selectedPlanId = activePlan.id,
                        isLockedByActiveRun = runState.status != RunStatus.IDLE && runState.status != RunStatus.COMPLETED,
                        onDismiss = { showPlansSheet = false },
                        onSelectPlan = { plan ->
                            scope.launch {
                                if (runState.status == RunStatus.COMPLETED) {
                                    controller.cancelRun()
                                }
                                repository.selectPlan(plan.id)
                            }
                        },
                        onEditPlan = { plan ->
                            showPlansSheet = false
                            editingPlan = plan
                            route = AppRoute.EDITOR
                        },
                        onDuplicatePlan = { plan ->
                            scope.launch {
                                val copy = plan.copy(
                                    id = UUID.randomUUID().toString(),
                                    name = "${plan.name} 副本",
                                    steps = plan.steps.map {
                                        IntervalStep(
                                            id = UUID.randomUUID().toString(),
                                            durationMinutes = it.durationMinutes,
                                            label = it.label
                                        )
                                    }
                                )
                                repository.savePlan(copy)
                            }
                        },
                        onDeletePlan = { plan ->
                            scope.launch { repository.deletePlan(plan.id) }
                        },
                        onCreateNewPlan = {
                            showPlansSheet = false
                            editingPlan = null
                            route = AppRoute.EDITOR
                        },
                        onAddFromTemplate = { tpl ->
                            scope.launch {
                                val copied = BuiltInTemplates.createUserCopy(tpl)
                                repository.savePlan(copied)
                                if (runState.status == RunStatus.COMPLETED) {
                                    controller.cancelRun()
                                }
                                repository.selectPlan(copied.id)
                            }
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    override fun onStop() {
        super.onStop()
        lifecycleScope.launch {
            SeqAlarmGlanceWidget.requestUpdate(this@MainActivity)
        }
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.getBooleanExtra(AlarmScheduler.EXTRA_SILENCE_ANTI_FORGET, false) == true) {
            intent.removeExtra(AlarmScheduler.EXTRA_SILENCE_ANTI_FORGET)
            lifecycleScope.launch {
                (application as SeqAlarmApp).timerController.silenceAntiForgetRinging()
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}
