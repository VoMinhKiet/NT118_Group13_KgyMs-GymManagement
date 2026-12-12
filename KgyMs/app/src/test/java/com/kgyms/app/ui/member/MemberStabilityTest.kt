package com.kgyms.app.ui.member

import com.kgyms.app.data.local.withOfflineMeasurements
import com.kgyms.app.data.model.User
import com.kgyms.app.viewmodel.workout.ExerciseVideoCatalog
import com.kgyms.app.viewmodel.workout.ExerciseVideoStatus
import org.junit.Assert.*
import org.junit.Test

class MemberStabilityTest {
    @Test fun legacyCacheRemainsUsableWithoutInventingMeasurements() {
        val restored = User(uid = "A").withOfflineMeasurements(Double.NaN, "", null)
        assertEquals("A", restored.uid)
        assertNull(restored.weight)
        assertEquals("", restored.weightUnit)
        assertNull(restored.height)
    }

    @Test fun verifiedMeasurementsKeepTheirUnitAndAccount() {
        val a = User(uid = "A").withOfflineMeasurements(175.0, "lb", 180.0)
        val b = User(uid = "B").withOfflineMeasurements(68.0, "KG", 171.0)
        assertEquals(175.0, requireNotNull(a.weight), 0.0)
        assertEquals("LB", a.weightUnit)
        assertEquals(180.0, requireNotNull(a.height), 0.0)
        assertEquals(68.0, requireNotNull(b.weight), 0.0)
        assertEquals("KG", b.weightUnit)
        assertNull(User(uid = "C").withOfflineMeasurements(175.0, "", null).weight)
    }

    @Test fun videoLinkCanArriveAfterLoadingAndOfflineNeverOffersPlay() {
        val catalog = ExerciseVideoCatalog()
        val url = "https://example.test/squat.mp4"
        assertEquals(ExerciseVideoStatus.Loading, catalog.guide("squat").status)
        assertEquals(ExerciseVideoStatus.Missing, catalog.copy(urls = emptyMap()).guide("squat").status)
        val loaded = catalog.copy(urls = mapOf("squat" to url), connected = true)
        assertEquals(url, loaded.guide("squat").url)
        assertEquals(ExerciseVideoStatus.Available, loaded.guide("squat").status)
        assertEquals(ExerciseVideoStatus.Offline, loaded.copy(connected = false).guide("squat").status)
        assertNull(loaded.copy(connected = false).guide("squat").url)
    }

    @Test fun missingInvalidAndFailedVideoLookupsKeepTheWrittenGuide() {
        val catalog = ExerciseVideoCatalog(urls = mapOf("squat" to "file:///video.mp4"), connected = true)
        assertEquals(ExerciseVideoStatus.Missing, catalog.guide("squat").status)
        assertNull(catalog.guide("squat").url)
        assertEquals(ExerciseVideoStatus.Error, catalog.copy(failed = true).guide("squat").status)
    }
}
