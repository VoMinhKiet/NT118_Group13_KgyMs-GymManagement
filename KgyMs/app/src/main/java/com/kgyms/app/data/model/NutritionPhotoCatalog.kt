package com.kgyms.app.data.model

import java.net.URI

internal object NutritionPhotoCatalog {
    private const val prefix = "/lmt9bi0c/image/upload/"
    private val original = Regex("""v[0-9]+/nutrition/(?:[A-Za-z0-9_-]+/)*[A-Za-z0-9_-]+\.(?:jpg|jpeg|png|webp)""")

    fun deliveryUrl(value: String): String? {
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (uri.scheme != "https" || uri.host != "res.cloudinary.com" || uri.port != -1 ||
            uri.rawUserInfo != null || uri.rawQuery != null || uri.rawFragment != null) return null
        val path = uri.rawPath ?: return null
        if (!path.startsWith(prefix)) return null
        val resource = path.removePrefix(prefix)
        if (!original.matches(resource)) return null
        return "https://res.cloudinary.com/${prefix.trimStart('/')}f_auto,q_auto,w_640,c_limit/$resource"
    }

    fun validated(raw: Map<String, String>): Map<String, String> =
        raw.mapNotNull { (id, url) ->
            val delivered = deliveryUrl(url)
            if (delivered != null && NutritionFoodCatalog.find(id) != null) id to delivered else null
        }.toMap()
}
