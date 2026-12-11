package com.kgyms.app.data.model

import org.junit.Assert.*
import org.junit.Test

class NutritionPhotoCatalogTest {
    private val chicken = "https://res.cloudinary.com/lmt9bi0c/image/upload/v123/nutrition/fdc_171477.jpg"

    @Test fun keepsKnownCatalogKeysAndRequestsABoundedDeliveryVariant() {
        val links = NutritionPhotoCatalog.validated(mapOf("fdc:171477" to chicken, "unknown" to chicken))
        assertEquals(setOf("fdc:171477"), links.keys)
        assertEquals("https://res.cloudinary.com/lmt9bi0c/image/upload/f_auto,q_auto,w_640,c_limit/v123/nutrition/fdc_171477.jpg",
            links["fdc:171477"])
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
        rejected.forEach { url -> assertNull(url, NutritionPhotoCatalog.deliveryUrl(url)) }
    }

    @Test fun missingOrInvalidRecordLeavesNoRemoteOverrideForBundledPhoto() {
        assertTrue(NutritionPhotoCatalog.validated(emptyMap()).isEmpty())
        assertTrue(NutritionPhotoCatalog.validated(mapOf("meal:lu_chicken" to "invalid")).isEmpty())
    }
}
