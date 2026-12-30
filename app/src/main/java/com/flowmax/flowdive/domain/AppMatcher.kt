package com.flowmax.flowdive.domain

data class InstalledApp(val label: String, val packageName: String)

object AppMatcher {
    private val aliases = mapOf(
        "واتساب" to "whatsapp", "واتس" to "whatsapp", "الواتساب" to "whatsapp",
        "يوتيوب" to "youtube", "اليوتيوب" to "youtube", "فيسبوك" to "facebook",
        "تيليجرام" to "telegram", "تلجرام" to "telegram", "انستقرام" to "instagram",
        "كروم" to "chrome", "الكاميرا" to "camera", "تيك توك" to "tiktok", "الخرائط" to "maps",
    ).mapKeys { TextNormalizer.normalize(it.key) }

    fun find(query: String, apps: List<InstalledApp>): InstalledApp? {
        val wanted = TextNormalizer.normalize(query).let { aliases[it] ?: it }
        if (wanted.length < 2) return null
        val named = apps.map { it to TextNormalizer.normalize(it.label) }
        return named.firstOrNull { it.second == wanted }?.first
            ?: named.filter { wanted in it.second }.minByOrNull { it.second.length }?.first
            ?: apps.filter { wanted in it.packageName.lowercase() }.minByOrNull { it.packageName.length }
    }
}
