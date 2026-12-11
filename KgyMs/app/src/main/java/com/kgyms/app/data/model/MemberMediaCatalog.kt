package com.kgyms.app.data.model

import com.kgyms.app.data.reference.WorkoutReferenceCatalog
import java.net.URI

internal enum class MemberMediaGroup(val node: String) {
    Nutrition("nutritionImageCatalog"),
    Exercise("exerciseImageCatalog"),
}

internal object MemberMediaCatalog {
    private const val origin = "https://res.cloudinary.com"
    private const val pathPrefix = "/lmt9bi0c/image/upload/"
    private val resource = Regex("""v[1-9][0-9]{0,18}/(nutrition/(?:fdc_[1-9][0-9]{0,9}|meal_[a-z0-9_]{1,80})|exercise-images/[a-z0-9-]{1,80})\.(?:jpg|jpeg|png|webp)""")
    private val sizes = listOf(160, 320, 640, 800)
    private val nutritionIds by lazy { NutritionFoodCatalog.foods.map { it.id }.toSet() }
    private val exerciseIds by lazy { WorkoutReferenceCatalog.snapshot().exercises.map { it.id }.toSet() }

    fun databaseKeys(group: MemberMediaGroup): Set<String> = when (group) {
        MemberMediaGroup.Nutrition -> nutritionIds
        MemberMediaGroup.Exercise -> exerciseIds
    }

    fun validated(group: MemberMediaGroup, raw: Map<String, String>): Map<String, String> {
        val known = databaseKeys(group)
        return buildMap {
            for ((id, url) in raw) {
                if (id !in known) continue
                val publicId = if (group == MemberMediaGroup.Exercise) "exercise-images/$id"
                    else "nutrition/${id.replace(':', '_')}"
                if (parse(url)?.groups?.get(1)?.value == publicId) {
                    val key = if (group == MemberMediaGroup.Exercise) "exercise:$id" else id
                    put(key, url)
                }
            }
        }
    }

    fun deliveryUrl(value: String, width: Int): String? {
        val parsed = parse(value) ?: return null
        if (width !in sizes) return null
        return "$origin${pathPrefix}f_auto,q_auto,w_$width,c_limit/${parsed.value}"
    }

    fun requestedWidth(widthPx: Int, heightPx: Int, crop: Boolean): Int {
        val equivalentWidth = heightPx.coerceAtLeast(0) * (4f / 3f)
        val required = if (crop) maxOf(widthPx.toFloat(), equivalentWidth) else minOf(widthPx.toFloat(), equivalentWidth)
        return sizes.firstOrNull { it >= required } ?: sizes.last()
    }

    private fun parse(value: String): MatchResult? {
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.rawAuthority != "res.cloudinary.com" ||
            uri.rawQuery != null || uri.rawFragment != null) return null
        val path = uri.rawPath ?: return null
        if (!path.startsWith(pathPrefix)) return null
        return resource.matchEntire(path.removePrefix(pathPrefix))
    }
}
