package com.kgyms.app.data.repository

import com.kgyms.app.data.model.AssetUnit
import com.kgyms.app.data.firebase.AssetService
import com.kgyms.app.data.model.ActivityLogAction
import com.kgyms.app.data.model.Asset
import com.kgyms.app.data.model.AssetStatus
import kotlinx.coroutines.flow.Flow

/**
 * Nguồn dữ liệu tài sản/máy móc (node assets/{assetId} trên Firebase Realtime Database).
 * Mọi thao tác ghi đều được lưu vào nhật ký hoạt động.
 */
class AssetRepository(
    private val assetService: AssetService = AssetService(),
    private val activityLogRepository: ActivityLogRepository = ActivityLogRepository()
) {
    fun observeAssets(): Flow<List<Asset>> = assetService.observeAssets()

    suspend fun addAsset(asset: Asset): String {
        val id = assetService.addAsset(asset)
        activityLogRepository.log(
            ActivityLogAction.ASSET,
            "thêm tài sản \"${asset.name}\" (SL ${asset.quantity})"
        )
        return id
    }

    suspend fun deleteAsset(id: String, name: String) {
        assetService.deleteAsset(id)
        activityLogRepository.log(ActivityLogAction.ASSET, "xóa tài sản \"$name\"")
    }

    /** Đổi trạng thái một máy. Máy hoạt động lại thì xoá ghi chú lỗi và ghi ngày bảo trì. */
    suspend fun setUnit(asset: Asset, number: Int, status: String, note: String, today: String) {
        val fixed = status == AssetStatus.WORKING
        val before = asset.machines.firstOrNull { it.number == number } ?: return
        val units = asset.machines.map {
            if (it.number == number) AssetUnit(number, status, if (fixed) "" else note) else it
        }
        val extra: Map<String, Any> =
            if (fixed && before.status != AssetStatus.WORKING) mapOf("lastMaintenanceDate" to today) else emptyMap()
        assetService.saveUnits(asset.id, units, extra)

        val what = when (status) {
            AssetStatus.BROKEN -> "báo hỏng \"${asset.name}\" máy #$number: $note"
            AssetStatus.MAINTENANCE -> "đưa \"${asset.name}\" máy #$number đi bảo trì: $note"
            else -> "xác nhận \"${asset.name}\" máy #$number hoạt động lại"
        }
        activityLogRepository.log(ActivityLogAction.ASSET, what)
    }
}
