package com.kgyms.app.ui.member.home

import android.content.Context
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.kgyms.app.data.local.VerifiedMemberProfileCache
import com.kgyms.app.data.model.User
import com.kgyms.app.ui.components.InlineExerciseVideo
import com.kgyms.app.ui.components.VideoLabels
import com.kgyms.app.ui.theme.KgyMsTheme
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MemberStabilityUiTest {
    @get:Rule val compose = createComposeRule()

    @Test fun reopenedOfflineCacheKeepsAmountsAndDoesNotMixOwners() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val a = "cache-test-${UUID.randomUUID()}"
        val b = "cache-test-${UUID.randomUUID()}"
        val cache = VerifiedMemberProfileCache(context)
        try {
            val verified = User(uid = a, role = "user", status = "active", gender = "male", age = 28)
            cache.save(verified.copy(weight = 171.0, weightUnit = "LB", height = 178.0))
            cache.save(verified.copy(uid = b, weight = 69.0, weightUnit = "KG", height = 174.0))
            val reopened = VerifiedMemberProfileCache(context)
            val pounds = requireNotNull(reopened.read(a))
            val kilos = requireNotNull(reopened.read(b))
            assertEquals("LB", pounds.weightUnit)
            assertEquals(171.0, requireNotNull(pounds.weight), 0.0)
            assertEquals(178.0, requireNotNull(pounds.height), 0.0)
            assertEquals("KG", kilos.weightUnit)
            assertEquals(69.0, requireNotNull(kilos.weight), 0.0)
        } finally {
            cache.invalidate(a)
            cache.invalidate(b)
        }
    }

    @Test fun missingLocalMediaShowsPlaybackErrorWithoutAccessingNetwork() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val absentMedia = context.cacheDir.resolve("missing-${UUID.randomUUID()}.mp4").toURI().toString()
        compose.setContent {
            KgyMsTheme {
                InlineExerciseVideo(absentMedia, VideoLabels("Fullscreen", "Exit fullscreen", "Paused", "Could not play video"),
                    Modifier.fillMaxSize())
            }
        }
        compose.waitUntil(10_000) { compose.onAllNodesWithText("Could not play video").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("Could not play video").assertIsDisplayed()
    }
}
