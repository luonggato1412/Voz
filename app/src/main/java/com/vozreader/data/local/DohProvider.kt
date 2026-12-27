package com.vozreader.data.local

enum class DohProvider(
    val key: String,
    val displayName: String,
) {
    CLOUDFLARE("cloudflare", "Cloudflare (1.1.1.1)"),
    GOOGLE("google", "Google (8.8.8.8)"),
    SYSTEM("system", "Hệ thống (Mặc định)"),
    ;

    companion object {
        fun fromKey(key: String?): DohProvider =
            entries.firstOrNull { it.key == key } ?: CLOUDFLARE
    }
}

data class DohSettings(
    val enabled: Boolean = true,
    val provider: DohProvider = DohProvider.CLOUDFLARE,
) {
    val effectiveProvider: DohProvider
        get() = if (enabled) provider else DohProvider.SYSTEM
}
