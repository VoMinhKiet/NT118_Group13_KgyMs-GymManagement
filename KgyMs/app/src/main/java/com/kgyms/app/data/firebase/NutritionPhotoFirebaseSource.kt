package com.kgyms.app.data.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.kgyms.app.BuildConfig
import com.kgyms.app.data.model.NutritionFoodCatalog
import com.kgyms.app.data.model.NutritionPhotoCatalog
import kotlinx.coroutines.tasks.await

/** Reads only public-food metadata. The app does not upload images or write the registry. */
internal suspend fun loadNutritionPhotoCatalog(context: Context, uid: String): Map<String, String> {
    if (!BuildConfig.NUTRITION_REMOTE_PHOTOS || context.packageName != "com.kgyms.app") return emptyMap()
    val app = FirebaseApp.getApps(context).firstOrNull {
        it.name == FirebaseApp.DEFAULT_APP_NAME && it.options.projectId == PersonalPlanProductionPolicy.PROJECT
    } ?: return emptyMap()
    val auth = FirebaseAuth.getInstance(app)
    if (auth.currentUser?.uid != uid) return emptyMap()
    val registry = FirebaseDatabase.getInstance(app, PersonalPlanProductionPolicy.DATABASE)
        .getReference("nutritionImageCatalog").get().await()
    if (auth.currentUser?.uid != uid) return emptyMap()
    val raw = NutritionFoodCatalog.foods.mapNotNull { food ->
        (registry.child(food.id).child("url").value as? String)?.let { food.id to it }
    }.toMap()
    return NutritionPhotoCatalog.validated(raw)
}
