package com.kgyms.app.ui.member

import com.kgyms.app.R
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.kgyms.app.ui.member.plan.planHeroAsset
import com.kgyms.app.ui.member.profile.DarkProfilePalette
import com.kgyms.app.ui.member.profile.LightProfilePalette
import com.kgyms.app.data.model.NutritionMealCatalog
import com.kgyms.app.data.model.NutritionFoodCatalog
import com.kgyms.app.ui.member.nutrition.ingredientPhoto
import com.kgyms.app.data.reference.WorkoutReferenceCatalog
import com.kgyms.app.ui.member.nutrition.mealPhoto
import com.kgyms.app.ui.member.workout.exercisePhoto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MemberPhotoResourcesTest {
    @Test fun memberTokensLeaveTheSharedAdminPaletteIntact() {
        assertEquals(Color(0xFFFAFAFD), DashboardLightPalette.background)
        assertEquals(Color(0xFF141414), DashboardDarkPalette.background)
        assertEquals(Color(0xFFC72D72), LightProfilePalette.accent)
        assertEquals(Color(0xFFBEACF5), DarkProfilePalette.accent)
    }

    @Test fun memberLightRetainsLavenderAndItsOriginalContrastRoles() {
        val scheme = memberColorScheme(dark = false)
        assertEquals(Color(0xFF7659F5), scheme.primary)
        assertEquals(Color.White, scheme.onPrimary)
        assertEquals(Color(0xFFF0EDFF), scheme.primaryContainer)
        assertEquals(Color(0xFFFAFAFD), scheme.background)
        assertEquals(Color.White, scheme.surface)
        assertEquals(Color(0xFF202334), scheme.onSurface)
        assertEquals(Color(0xFF31C9A1), scheme.tertiary)
        assertEquals(Color(0xFFAB98FF), scheme.inversePrimary)
    }

    @Test fun memberDarkMapsControlsAndElevationsToTheCharcoalPalette() {
        val scheme = memberColorScheme(dark = true)
        assertEquals(Color(0xFFFF914D), scheme.primary)
        assertEquals(Color(0xFF3D2B20), scheme.primaryContainer)
        assertEquals(scheme.primary, scheme.primaryFixed)
        assertEquals(scheme.primary, scheme.secondaryFixed)
        assertEquals(scheme.primaryContainer, scheme.secondaryContainer)
        assertEquals(Color(0xFF141414), scheme.background)
        assertEquals(scheme.background, scheme.onPrimary)
        assertEquals(Color(0xFF222222), scheme.surface)
        assertEquals(Color(0xFF2C2C2C), scheme.surfaceContainerHigh)
        assertEquals(scheme.surfaceContainerHigh, scheme.inverseSurface)
        assertEquals(Color.Transparent, scheme.surfaceTint)
        assertEquals(Color(0xFF383838), scheme.outlineVariant)
        assertEquals(Color(0xFFFAFAFA), scheme.onSurface)
        assertEquals(Color(0xFFAFAFAF), scheme.onSurfaceVariant)
        assertEquals(Color(0xFF41D9A2), scheme.tertiary)
    }

    @Test fun memberDarkTextAndSelectedControlsMeetContrast() {
        val scheme = memberColorScheme(dark = true)
        val pairs = mapOf(
            "primary action" to (scheme.onPrimary to scheme.primary),
            "selected filter" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
            "secondary text" to (scheme.onSurfaceVariant to scheme.surfaceContainerHigh),
            "body" to (scheme.onSurface to scheme.surface),
            "snackbar action" to (scheme.inversePrimary to scheme.inverseSurface),
            "completion" to (scheme.tertiary to scheme.surface),
            "interactive outline" to (scheme.outline to scheme.surfaceVariant),
        )
        pairs.forEach { (role, colors) ->
            val (foreground, background) = colors
            val lumA = foreground.luminance()
            val lumB = background.luminance()
            val contrast = (maxOf(lumA, lumB) + .05f) / (minOf(lumA, lumB) + .05f)
            assertTrue("$role contrast: $contrast", contrast >= 4.5f)
        }
    }

    @Test fun memberDesignUsesNutritionFoundationAndAccessibleSemanticTones() {
        for (dark in listOf(false, true)) {
            val design = memberDesignColors(dark)
            val scheme = memberDesignColorScheme(dark)
            val palette = design.palette
            assertEquals(Color(if (dark) 0xFF141414 else 0xFFF8FBF8), nutritionFoundationPalette(dark).background)
            assertEquals(Color(if (dark) 0xFF141414 else 0xFFF0F5F3), palette.background)
            assertEquals(Color(if (dark) 0xFFE07A52 else 0xFF087846), scheme.primary)
            assertEquals(Color(if (dark) 0xFF1E1E1E else 0xFFFFFFFF), scheme.surface)
            assertEquals(palette.border, scheme.outlineVariant)
            assertEquals(palette.danger, scheme.error)
            assertEquals(design.activity.fill, scheme.secondary)
            assertEquals(design.success.fill, scheme.tertiary)
            if (dark) {
                assertEquals(Color(0xFF79D6DF), scheme.secondary)
                MemberDarkFeatureGradient.forEach { stop ->
                    listOf(MemberFeatureInk, MemberDarkFeatureMuted).forEach { ink ->
                        val contrast = (ink.luminance() + .05f) / (stop.luminance() + .05f)
                        assertTrue("Banner contrast: $contrast", contrast >= 4.5f)
                    }
                }
            } else {
                assertEquals(Color(0xFF82E7AA), scheme.inversePrimary)
            }
            val pairs = mapOf(
                "primary action" to (scheme.onPrimary to scheme.primary),
                "selected filter" to (scheme.onSecondaryContainer to scheme.secondaryContainer),
                "selected primary" to (scheme.onPrimaryContainer to scheme.primaryContainer),
                "body" to (scheme.onSurface to scheme.surface),
                "muted text" to (scheme.onSurfaceVariant to scheme.surfaceContainerHigh),
                "outline" to (scheme.outline to scheme.surfaceVariant),
                "snackbar action" to (scheme.inversePrimary to scheme.inverseSurface),
                "warning" to (design.energy.ink to design.energy.surface),
                "warning on card" to (design.energy.ink to scheme.surface),
                "completed" to (design.success.ink to design.success.surface),
            )
            pairs.forEach { (role, colors) ->
                val (foreground, background) = colors
                val foregroundLuminance = foreground.luminance()
                val backgroundLuminance = background.luminance()
                val contrast = (maxOf(foregroundLuminance, backgroundLuminance) + .05f) /
                    (minOf(foregroundLuminance, backgroundLuminance) + .05f)
                assertTrue("dark=$dark $role contrast: $contrast", contrast >= 4.5f)
            }
        }
    }

    @Test fun planHeroesUseSeparateAssetsForDarkMode() {
        assertEquals(R.drawable.member_plan_training_light, planHeroAsset(dark = false, rest = false))
        assertEquals(R.drawable.member_plan_recovery_light, planHeroAsset(dark = false, rest = true))
        assertEquals(R.drawable.plan_hero_workout_dark, planHeroAsset(dark = true, rest = false))
        assertEquals(R.drawable.plan_hero_rest_dark, planHeroAsset(dark = true, rest = true))
    }

    @Test fun photoSamplingKeepsEnoughPixelsForCropAndFit() {
        assertEquals(4, memberPhotoSampleSize(800, 140, 140, crop = false))
        assertEquals(2, memberPhotoSampleSize(800, 140, 160, crop = true))
        assertEquals(1, memberPhotoSampleSize(800, 560, 420, crop = false))
        assertEquals(4, memberPhotoSampleSize(640, 120, 100, crop = true))
    }

    @Test fun exerciseCatalogHasOnePhotoPerExercise() {
        val ids = WorkoutReferenceCatalog.snapshot().exercises.map { it.id }
        val photos = ids.map(::exercisePhoto)
        ids.zip(photos).forEach { (id, photo) -> assertNotNull(id, photo) }
        assertEquals(ids.size, photos.toSet().size)
        assertEquals(R.drawable.exercise_seated_leg_curl, exercisePhoto("seated-leg-curl"))
        assertEquals(R.drawable.exercise_tempo_squat, exercisePhoto("tempo-squat"))
        assertNull(exercisePhoto("unknown-exercise"))
    }

    @Test fun eachIngredientHasItsOwnPhotoAndPreparationState() {
        val ids = NutritionFoodCatalog.foods.mapNotNull { it.ingredient?.libraryId }
        val photos = ids.map(::ingredientPhoto)
        ids.zip(photos).forEach { (id, photo) -> assertNotNull("FDC $id", photo) }
        assertEquals(ids.size, photos.toSet().size)
        assertEquals(R.drawable.food_raw_egg, ingredientPhoto(171287))
        assertEquals(R.drawable.food_egg, ingredientPhoto(173424))
        assertNull(ingredientPhoto(null))
    }

    @Test fun nutritionCatalogHasOnePhotoPerRecipeIncludingVietnameseMeals() {
        val ids = NutritionMealCatalog.meals.map { it.id }
        val photos = ids.map(::mealPhoto)
        ids.zip(photos).forEach { (id, photo) -> assertNotNull(id, photo) }
        assertEquals(ids.size, photos.toSet().size)
        assertEquals(R.drawable.meal_bf_pho_ga, mealPhoto("bf_pho_ga"))
        assertEquals(R.drawable.meal_di_salmon, mealPhoto("di_salmon"))
        assertNull(mealPhoto("unknown-meal"))
        assertNull(mealPhoto(null))
    }
}
