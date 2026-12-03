package com.kgyms.app.data.repository

import com.google.firebase.auth.FirebaseAuth
import com.kgyms.app.data.cloudinary.CloudinaryService
import com.kgyms.app.data.firebase.FirestoreService
import com.kgyms.app.data.model.ActivityLogAction

/** Ảnh đại diện: file nằm trên Cloudinary, users/{uid}/avatarUrl chỉ giữ đường link. */
class AvatarRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val database: FirestoreService = FirestoreService(),
    private val cloudinary: CloudinaryService = CloudinaryService(),
    private val activityLogRepository: ActivityLogRepository = ActivityLogRepository(),
) {
    private fun requireOwner(uid: String) {
        check(uid.isNotBlank() && auth.currentUser?.uid == uid) { "Account changed" }
    }

    suspend fun avatarUrl(uid: String): String {
        requireOwner(uid)
        return (database.getUser(uid) ?: error("Missing user profile")).avatarUrl
    }

    suspend fun download(url: String): ByteArray = cloudinary.download(url)

    suspend fun upload(uid: String, image: ByteArray): String {
        requireOwner(uid)
        val url = cloudinary.uploadAvatar(image)
        save(uid, url)
        return url
    }

    /** Chỉ gỡ link; unsigned preset không cho xoá file trên Cloudinary. */
    suspend fun remove(uid: String) = save(uid, "")

    private suspend fun save(uid: String, url: String) {
        requireOwner(uid)
        database.updateMemberAvatar(uid, url)
        activityLogRepository.log(ActivityLogAction.ACCOUNT, "cập nhật ảnh đại diện", uid)
    }
}
