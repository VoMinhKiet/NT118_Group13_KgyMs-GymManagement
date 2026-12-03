package com.kgyms.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Test

class AssetUnitsTest {

    private fun statuses(units: List<AssetUnit>) = units.map { it.status }

    @Test fun legacyBrokenMarksOnlyFirstMachine() {
        val asset = Asset(quantity = 3, status = AssetStatus.BROKEN)
        assertEquals(listOf(AssetStatus.BROKEN, AssetStatus.WORKING, AssetStatus.WORKING), statuses(asset.machines))
    }

    @Test fun legacyMaintenanceMarksEveryMachine() {
        val asset = Asset(quantity = 2, status = AssetStatus.MAINTENANCE)
        assertEquals(listOf(AssetStatus.MAINTENANCE, AssetStatus.MAINTENANCE), statuses(asset.machines))
    }

    @Test fun storedUnitsWinOverLegacyStatus() {
        val asset = Asset(quantity = 3, status = AssetStatus.BROKEN, units = listOf(AssetUnit(2, AssetStatus.BROKEN, "x")))
        assertEquals(listOf(AssetStatus.WORKING, AssetStatus.BROKEN, AssetStatus.WORKING), statuses(asset.machines))
        assertEquals(AssetStatus.BROKEN, AssetUnits.overall(asset.machines))
    }
}
