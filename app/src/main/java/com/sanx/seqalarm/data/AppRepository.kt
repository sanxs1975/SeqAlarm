package com.sanx.seqalarm.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sanx.seqalarm.model.ActiveRunState
import com.sanx.seqalarm.model.AppSettings
import com.sanx.seqalarm.model.IntervalStep
import com.sanx.seqalarm.model.ReminderPlan
import com.sanx.seqalarm.widget.SeqAlarmGlanceWidget
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "seq_alarm_prefs")

class AppRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private object Keys {
        val PLANS = stringPreferencesKey("plans_json")
        val RUN_STATE = stringPreferencesKey("run_state_json")
        val SETTINGS = stringPreferencesKey("settings_json")
        val SELECTED_PLAN_ID = stringPreferencesKey("selected_plan_id")
    }

    val plansFlow: Flow<List<ReminderPlan>> = context.dataStore.data.map { prefs ->
        decodePlans(prefs[Keys.PLANS])
    }

    val selectedPlanIdFlow: Flow<String> = context.dataStore.data.map { prefs ->
        val plans = decodePlans(prefs[Keys.PLANS])
        val savedId = prefs[Keys.SELECTED_PLAN_ID]
        if (savedId != null && plans.any { it.id == savedId }) {
            savedId
        } else {
            plans.firstOrNull()?.id.orEmpty()
        }
    }

    val runStateFlow: Flow<ActiveRunState> = context.dataStore.data.map { prefs ->
        decodeRunState(prefs[Keys.RUN_STATE])
    }

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        decodeSettings(prefs[Keys.SETTINGS])
    }

    suspend fun ensureInitialized() {
        context.dataStore.edit { prefs ->
            if (prefs[Keys.PLANS] == null) {
                val defaultPlans = listOf(createDefaultPlan())
                prefs[Keys.PLANS] = json.encodeToString(defaultPlans)
                prefs[Keys.SELECTED_PLAN_ID] = defaultPlans.first().id
            }
            if (prefs[Keys.SETTINGS] == null) {
                prefs[Keys.SETTINGS] = json.encodeToString(AppSettings())
            }
            if (prefs[Keys.RUN_STATE] == null) {
                val plans = decodePlans(prefs[Keys.PLANS])
                prefs[Keys.RUN_STATE] = json.encodeToString(
                    ActiveRunState(planId = plans.firstOrNull()?.id.orEmpty())
                )
            }
        }
    }

    suspend fun getPlansSnapshot(): List<ReminderPlan> {
        val prefs = context.dataStore.data.first()
        return decodePlans(prefs[Keys.PLANS])
    }

    suspend fun getSelectedPlanIdSnapshot(): String {
        return selectedPlanIdFlow.first()
    }

    suspend fun getRunStateSnapshot(): ActiveRunState {
        val prefs = context.dataStore.data.first()
        return decodeRunState(prefs[Keys.RUN_STATE])
    }

    suspend fun getSettingsSnapshot(): AppSettings {
        val prefs = context.dataStore.data.first()
        return decodeSettings(prefs[Keys.SETTINGS])
    }

    suspend fun selectPlan(planId: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SELECTED_PLAN_ID] = planId
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun savePlan(plan: ReminderPlan) {
        context.dataStore.edit { prefs ->
            val current = decodePlans(prefs[Keys.PLANS]).toMutableList()
            val idx = current.indexOfFirst { it.id == plan.id }
            val updated = plan.copy(updatedAtMs = System.currentTimeMillis())
            if (idx >= 0) {
                current[idx] = updated
            } else {
                current.add(updated)
            }
            prefs[Keys.PLANS] = json.encodeToString(current)
            prefs[Keys.SELECTED_PLAN_ID] = updated.id
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun deletePlan(planId: String) {
        context.dataStore.edit { prefs ->
            val current = decodePlans(prefs[Keys.PLANS]).filterNot { it.id == planId }
            val finalPlans = current.ifEmpty { listOf(createDefaultPlan()) }
            prefs[Keys.PLANS] = json.encodeToString(finalPlans)
            if (prefs[Keys.SELECTED_PLAN_ID] == planId) {
                prefs[Keys.SELECTED_PLAN_ID] = finalPlans.first().id
            }
        }
        SeqAlarmGlanceWidget.requestUpdate(context)
    }

    suspend fun updateRunState(transform: (ActiveRunState) -> ActiveRunState) {
        context.dataStore.edit { prefs ->
            val current = decodeRunState(prefs[Keys.RUN_STATE])
            prefs[Keys.RUN_STATE] = json.encodeToString(transform(current))
        }
    }

    suspend fun updateSettings(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = decodeSettings(prefs[Keys.SETTINGS])
            prefs[Keys.SETTINGS] = json.encodeToString(transform(current))
        }
    }

    private fun decodePlans(raw: String?): List<ReminderPlan> {
        if (raw.isNullOrBlank()) return listOf(createDefaultPlan())
        return runCatching {
            json.decodeFromString<List<ReminderPlan>>(raw).ifEmpty { listOf(createDefaultPlan()) }
        }.getOrElse { listOf(createDefaultPlan()) }
    }

    private fun decodeRunState(raw: String?): ActiveRunState {
        if (raw.isNullOrBlank()) return ActiveRunState()
        return runCatching {
            json.decodeFromString<ActiveRunState>(raw)
        }.getOrElse { ActiveRunState() }
    }

    private fun decodeSettings(raw: String?): AppSettings {
        if (raw.isNullOrBlank()) return AppSettings()
        return runCatching {
            json.decodeFromString<AppSettings>(raw)
        }.getOrElse { AppSettings() }
    }

    companion object {
        fun createDefaultPlan(): ReminderPlan = ReminderPlan(
            id = "default-rhythm",
            name = "日常节奏（示例）",
            steps = listOf(
                IntervalStep(id = "step-1", durationMinutes = 30, label = "第一段"),
                IntervalStep(id = "step-2", durationMinutes = 60, label = "第二段"),
                IntervalStep(id = "step-3", durationMinutes = 60, label = "第三段"),
                IntervalStep(id = "step-4", durationMinutes = 90, label = "第四段"),
                IntervalStep(id = "step-5", durationMinutes = 90, label = "第五段")
            )
        )
    }
}
