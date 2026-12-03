package com.kgyms.app.data.firebase

import com.google.firebase.database.FirebaseDatabase
import kotlinx.coroutines.tasks.await

/** Thông tin phòng tập tại gymInfo. Người đã đăng nhập đọc được số điện thoại. */
class GymInfoService {
    suspend fun hotline(): String? = FirebaseDatabase.getInstance(
        "https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/"
    ).getReference("gymInfo/phone").get().await().getValue(String::class.java)
}
