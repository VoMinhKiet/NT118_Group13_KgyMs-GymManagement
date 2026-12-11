package com.kgyms.app.data.firebase

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import com.kgyms.app.data.logMemberMedia
import com.kgyms.app.data.model.MemberMediaCatalog
import com.kgyms.app.data.model.MemberMediaGroup
import kotlinx.coroutines.tasks.await

/** Fetches metadata once per enabled catalog. It never downloads media or writes to RTDB. */
internal suspend fun loadMemberMediaCatalog(context: Context, uid: String, group: MemberMediaGroup): Map<String, String>? {
    if (context.packageName != "com.kgyms.app") {
        logMemberMedia { "CATALOG_SKIP catalog=${group.node} reason=PACKAGE_MISMATCH" }
        return null
    }
    val app = FirebaseApp.getApps(context).firstOrNull { it.name == FirebaseApp.DEFAULT_APP_NAME }
    if (app == null || app.options.projectId != PersonalPlanProductionPolicy.PROJECT) {
        logMemberMedia { "CATALOG_SKIP catalog=${group.node} reason=${if (app == null) "FIREBASE_APP_MISSING" else "FIREBASE_PROJECT_MISMATCH"}" }
        return null
    }
    val auth = FirebaseAuth.getInstance(app)
    if (auth.currentUser?.uid != uid) {
        logMemberMedia { "CATALOG_SKIP catalog=${group.node} reason=AUTH_UID_MISMATCH" }
        return null
    }
    logMemberMedia { "CATALOG_READ catalog=${group.node} phase=START" }
    val registry = FirebaseDatabase.getInstance(app, PersonalPlanProductionPolicy.DATABASE)
        .getReference(group.node).get().await()
    if (auth.currentUser?.uid != uid) {
        logMemberMedia { "CATALOG_SKIP catalog=${group.node} reason=AUTH_CHANGED_DURING_READ" }
        return null
    }
    val knownUrls = MemberMediaCatalog.databaseKeys(group).mapNotNull { id ->
        (registry.child(id).child("url").value as? String)?.let { id to it }
    }.toMap()
    logMemberMedia { "CATALOG_READ catalog=${group.node} phase=OK rows=${registry.childrenCount} knownUrls=${knownUrls.size}" }
    return knownUrls
}
