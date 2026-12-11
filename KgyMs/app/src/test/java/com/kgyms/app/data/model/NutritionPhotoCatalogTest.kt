package com.kgyms.app.data.model

import org.junit.Assert.*
import org.junit.Test

class NutritionPhotoCatalogTest {
    private val chicken = "https://res.cloudinary.com/lmt9bi0c/image/upload/v123/nutrition/fdc_171477.jpg"

    @Test fun keepsKnownCatalogKeysAndRequestsABoundedDeliveryVariant() {
        val links = MemberMediaCatalog.validated(MemberMediaGroup.Nutrition, mapOf("fdc:171477" to chicken, "unknown" to chicken))
        assertEquals(setOf("fdc:171477"), links.keys)
        assertEquals("https://res.cloudinary.com/lmt9bi0c/image/upload/f_auto,q_auto,w_640,c_limit/v123/nutrition/fdc_171477.jpg",
            links["fdc:171477"]?.let { MemberMediaCatalog.deliveryUrl(it, 640) })
    }

    @Test fun rejectsUntrustedHostsSchemesCredentialsAndNonNutritionPaths() {
        val rejected = listOf(
            chicken.replace("https:", "http:"),
            chicken.replace("res.cloudinary.com", "res.cloudinary.com.example.invalid"),
            chicken.replace("res.cloudinary.com", "user@res.cloudinary.com"),
            chicken.replace("lmt9bi0c", "another-cloud"),
            chicken.replace("/nutrition/", "/avatar/"),
            chicken.replace("/nutrition/", "/nutrition/%2e%2e/"),
            chicken.replace(".jpg", ".svg"),
            "$chicken?other=1",
        )
        rejected.forEach { url -> assertNull(url, MemberMediaCatalog.deliveryUrl(url, 640)) }
    }

    @Test fun missingOrInvalidRecordLeavesNoRemoteOverrideForBundledPhoto() {
        assertTrue(MemberMediaCatalog.validated(MemberMediaGroup.Nutrition, emptyMap()).isEmpty())
        assertTrue(MemberMediaCatalog.validated(MemberMediaGroup.Nutrition, mapOf("meal:lu_chicken" to "invalid")).isEmpty())
    }

    @Test fun stableWorkoutIdsShareTheVideoKeyWithoutUsingTheVideoNode() {
        val squat = "https://res.cloudinary.com/lmt9bi0c/image/upload/v123/exercise-images/squat.jpg"
        val links = MemberMediaCatalog.validated(MemberMediaGroup.Exercise,
            mapOf("squat" to squat, "plank" to squat, "unknown" to squat))
        assertEquals(mapOf("exercise:squat" to squat), links)
        assertTrue(MemberMediaCatalog.validated(MemberMediaGroup.Nutrition, mapOf("fdc:171477" to squat)).isEmpty())
        assertTrue(MemberMediaCatalog.validated(MemberMediaGroup.Nutrition, mapOf("fdc:173944" to chicken)).isEmpty())
        assertEquals(78, MemberMediaCatalog.databaseKeys(MemberMediaGroup.Nutrition).size)
        assertEquals(26, MemberMediaCatalog.databaseKeys(MemberMediaGroup.Exercise).size)
    }

    @Test fun onScreenSizeChoosesABoundedCdnVariant() {
        assertEquals(160, MemberMediaCatalog.requestedWidth(120, 90, crop = true))
        assertEquals(320, MemberMediaCatalog.requestedWidth(250, 140, crop = true))
        assertEquals(640, MemberMediaCatalog.requestedWidth(100, 400, crop = true))
        assertEquals(160, MemberMediaCatalog.requestedWidth(100, 400, crop = false))
        assertEquals(800, MemberMediaCatalog.requestedWidth(1600, 1200, crop = true))
        assertNull(MemberMediaCatalog.deliveryUrl(chicken, 900))
    }

    @Test fun acceptsAllThreePilotRegistryKeysAndBuildsTheirThumbnailUrls() {
        val origin = "https://res.cloudinary.com/lmt9bi0c/image/upload/"
        val squat = "v1796969879/exercise-images/squat.jpg"
        val food = "v1796969881/nutrition/fdc_171477.jpg"
        val meal = "v1796969883/nutrition/meal_bf_oats.jpg"
        val nutrition = MemberMediaCatalog.validated(MemberMediaGroup.Nutrition, mapOf("fdc:171477" to origin + food, "meal:bf_oats" to origin + meal))
        val exercise = MemberMediaCatalog.validated(MemberMediaGroup.Exercise, mapOf("squat" to origin + squat))
        val deliveryUrls = (nutrition + exercise).mapValues { (_, url) -> MemberMediaCatalog.deliveryUrl(url, 320) }
        val thumbnail = origin + "f_auto,q_auto,w_320,c_limit/"
        assertEquals(mapOf("fdc:171477" to thumbnail + food, "meal:bf_oats" to thumbnail + meal, "exercise:squat" to thumbnail + squat), deliveryUrls)
    }
}
