package com.kgyms.app.data.firebase

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import com.kgyms.app.data.model.AssetUnits
import com.kgyms.app.data.model.AssetUnit
import com.google.firebase.database.DataSnapshot
import com.google.firebase.database.DatabaseError
import com.google.firebase.database.FirebaseDatabase
import com.google.firebase.database.ValueEventListener
import com.kgyms.app.data.model.Asset
import com.kgyms.app.data.model.AssetCategory
import com.kgyms.app.data.model.AssetStatus
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.tasks.await

/**
 * Đọc/ghi node assets/{assetId} trên Firebase Realtime Database.
 * Rules chỉ cho admin đọc và ghi node này.
 */
class AssetService(
    database: FirebaseDatabase = FirebaseDatabase.getInstance(
        "https://kgyms-72c74-default-rtdb.asia-southeast1.firebasedatabase.app/"
    )
) {
    private val assetsReference = database.getReference("assets")

    /** Lắng nghe realtime toàn bộ danh sách máy, sắp xếp theo tên. */
    fun observeAssets(): Flow<List<Asset>> = callbackFlow<DataSnapshot> {
        val listener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                trySend(snapshot)
            }

            override fun onCancelled(error: DatabaseError) {
                close(error.toException())
            }
        }

        assetsReference.addValueEventListener(listener)

        awaitClose {
            assetsReference.removeEventListener(listener)
        }
    }
        .conflate()
        .map { snapshot ->
            snapshot.children
                .mapNotNull { child ->
                    val key = child.key ?: return@mapNotNull null
                    // Bỏ qua bản ghi giữ chỗ như "_sample".
                    if (key.startsWith("_")) null else child.toAsset(key)
                }
                .sortedBy { it.name.lowercase() }
        }
        .flowOn(Dispatchers.Default)

    /** Thêm máy mới với key do Firebase sinh (push), trả về id. */
    suspend fun addAsset(asset: Asset): String {
        val node = assetsReference.push()
        val id = requireNotNull(node.key) { "Không tạo được mã máy." }

        node.setValue(asset.toMap()).await()

        return id
    }

    suspend fun deleteAsset(id: String) {
        require(id.isNotBlank()) {
            "Mã máy không hợp lệ."
        }

        assetsReference.child(id).removeValue().await()
    }

    /** Cập nhật một vài trường của máy (dùng cho phiếu bảo trì / đánh dấu đã sửa). */
    suspend fun updateAssetFields(id: String, updates: Map<String, Any>) {
        require(id.isNotBlank()) {
            "Mã máy không hợp lệ."
        }

        assetsReference.child(id).updateChildren(updates).await()
    }

    /** Ghi lại toàn bộ từng máy và trạng thái chung của loại. Key "u1" để Firebase không ép thành mảng. */
    suspend fun saveUnits(id: String, units: List<AssetUnit>, extra: Map<String, Any> = emptyMap()) {
        updateAssetFields(
            id,
            extra + mapOf(
                "units" to units.associate { "u${it.number}" to mapOf("status" to it.status, "note" to it.note) },
                "quantity" to units.size,
                "status" to AssetUnits.overall(units)
            )
        )
    }

    private fun Asset.toMap(): Map<String, Any> = mapOf(
        "name" to name,
        "category" to category,
        "brand" to brand,
        "quantity" to quantity,
        "status" to status,
        "location" to location,
        "purchaseDate" to purchaseDate,
        "lastMaintenanceDate" to lastMaintenanceDate,
        "nextMaintenanceDate" to nextMaintenanceDate,
        "warrantyMonths" to warrantyMonths,
        "imageUrl" to imageUrl,
        "description" to description
    )

    private fun DataSnapshot.toAsset(id: String): Asset {
        return Asset(
            id = id,
            name = child("name").stringValue(),
            category = child("category").stringValue().ifBlank { AssetCategory.OTHER },
            brand = child("brand").stringValue(),
            quantity = child("quantity").intValue(),
            status = child("status").stringValue().ifBlank { AssetStatus.WORKING },
            location = child("location").stringValue(),
            purchaseDate = child("purchaseDate").stringValue(),
            lastMaintenanceDate = child("lastMaintenanceDate").stringValue(),
            nextMaintenanceDate = child("nextMaintenanceDate").stringValue(),
            warrantyMonths = child("warrantyMonths").intValue(),
            imageUrl = child("imageUrl").stringValue(),
            description = child("description").stringValue(),
            units = child("units").children.mapNotNull { unit ->
                val number = unit.key?.removePrefix("u")?.toIntOrNull() ?: return@mapNotNull null
                AssetUnit(number, unit.child("status").stringValue().ifBlank { AssetStatus.WORKING },
                    unit.child("note").stringValue())
            }.sortedBy { it.number }
        )
    }

    private fun DataSnapshot.stringValue(): String {
        return value?.toString().orEmpty()
    }

    private fun DataSnapshot.intValue(): Int {
        return when (val raw = value) {
            is Number -> raw.toInt()
            else -> raw?.toString()?.toDoubleOrNull()?.toInt() ?: 0
        }
    }
}
