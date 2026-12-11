package com.kgyms.app.data.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.kgyms.app.data.model.MemberMediaCatalog
import com.kgyms.app.data.model.MemberMediaGroup
import kotlinx.coroutines.tasks.await

/** Fetches metadata once per enabled catalog. It never downloads media or writes to RTDB. */
internal suspend fun loadMemberMediaCatalog(context: Context, uid: String, group: MemberMediaGroup): Map<String, String>? {
    if (context.packageName != "com.kgyms.app") return null
    val app = FirebaseApp.getApps(context).firstOrNull {
        it.name == FirebaseApp.DEFAULT_APP_NAME && it.options.projectId == PersonalPlanProductionPolicy.PROJECT
    } ?: return null
    val auth = FirebaseAuth.getInstance(app)
    if (auth.currentUser?.uid != uid) return null
    val registry = FirebaseDatabase.getInstance(app, PersonalPlanProductionPolicy.DATABASE)
        .getReference(group.node).get().await()
    if (auth.currentUser?.uid != uid) return null
    return MemberMediaCatalog.databaseKeys(group).mapNotNull { id ->
        (registry.child(id).child("url").value as? String)?.let { id to it }
    }.toMap()
}
