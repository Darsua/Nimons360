package com.nimons360.app.util

object Constants {
    const val BASE_URL = "https://mad.labpro.hmif.dev/"
    const val WS_URL = "wss://mad.labpro.hmif.dev/ws/live"

    val FAMILY_ICON_URLS = listOf(
        "https://mad.labpro.hmif.dev/assets/family_icon_1.png",
        "https://mad.labpro.hmif.dev/assets/family_icon_2.png",
        "https://mad.labpro.hmif.dev/assets/family_icon_3.png",
        "https://mad.labpro.hmif.dev/assets/family_icon_4.png",
        "https://mad.labpro.hmif.dev/assets/family_icon_5.png",
        "https://mad.labpro.hmif.dev/assets/family_icon_6.png",
        "https://mad.labpro.hmif.dev/assets/family_icon_7.png",
        "https://mad.labpro.hmif.dev/assets/family_icon_8.png",
    )

    const val WS_PRESENCE_INTERVAL_MS = 1000L
    const val WS_OFFLINE_THRESHOLD_MS = 5000L
    const val WS_CLEANUP_INTERVAL_MS = 1000L
    const val WS_RECONNECT_DELAY_MS = 1500L
}
