package com.kgyms.app.ui.member.nutrition

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.kgyms.app.data.firebase.NutritionFirebaseService
import com.kgyms.app.data.firebase.NutritionCalendarFirebase
import com.kgyms.app.BuildConfig
import com.kgyms.app.data.local.NutritionJournalPreferences
import com.kgyms.app.data.local.NutritionCalendarPreferences
import com.kgyms.app.data.model.PlanDates
import com.kgyms.app.data.repository.NutritionCalendarRepository
import com.kgyms.app.data.repository.NutritionRepository
import java.util.TimeZone

internal val LocalNutritionRepository = staticCompositionLocalOf<NutritionRepository?> { null }
internal val LocalNutritionCalendar = staticCompositionLocalOf<NutritionCalendarRepository?> { null }

internal fun nutritionToday(): String = PlanDates.date(System.currentTimeMillis(), TimeZone.getDefault().id)

@Composable
internal fun rememberNutritionCalendar(uid: String?, legacy: NutritionRepository?): NutritionCalendarRepository? {
    val context = LocalContext.current.applicationContext
    val calendar = remember(context, uid) {
        uid?.takeIf(String::isNotBlank)?.let { owner ->
            val remote = if (BuildConfig.NUTRITION_CALENDAR_SYNC) NutritionCalendarFirebase.production(context, owner) else null
            NutritionCalendarRepository(owner, NutritionCalendarPreferences(context, owner), remote)
        }
    }
    val ownerLegacy = legacy?.takeIf { it.uid == uid }
    LaunchedEffect(calendar, ownerLegacy) {
        if (calendar != null) {
            if (ownerLegacy == null) calendar.load(nutritionToday(), null)
            else ownerLegacy.view.collect { view ->
                calendar.load(nutritionToday(), view.plan.takeUnless { view.cloudConflict != null })
            }
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(calendar, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) { calendar?.run(::nutritionToday) }
    }
    return calendar
}

@Composable
internal fun rememberNutritionRepository(uid: String?): NutritionRepository? {
    val context = LocalContext.current.applicationContext
    val repository = remember(context, uid) {
        uid?.let { owner ->
            runCatching { NutritionFirebaseService.production(context, owner) }.getOrNull()?.let { service ->
                NutritionRepository(owner, NutritionJournalPreferences(context, owner), service, service::ownsSession)
            }
        }
    }
    LaunchedEffect(repository) { repository?.run() }
    DisposableEffect(repository) { onDispose { repository?.close() } }
    return repository
}
