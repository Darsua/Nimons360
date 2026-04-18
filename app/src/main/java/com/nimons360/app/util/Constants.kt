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

    const val MAP_PIN_CIRCLE_RADIUS_DP = 18
    const val MAP_PIN_ARROW_HEIGHT_DP = 16
    const val MAP_PIN_ARROW_HALF_WIDTH_DP = 5
    const val MAP_PIN_BORDER_DP = 2
    const val MAP_PIN_ARROW_HEADING_THRESHOLD_DEG = 5f

    const val MAP_DEFAULT_ZOOM = 15.0
    const val MAP_AUTOCENTER_ZOOM = 17.0
    const val MAP_MIN_ZOOM = 3.0
    const val MAP_PLACEMENT_PANEL_MARGIN_BOTTOM_DP = 96
    const val MAP_PLACEMENT_PANEL_MARGIN_BOTTOM_ACTIVE_DP = 16
    const val MAP_MAX_SCROLL_LAT = 85.0
    const val MAP_MAX_SCROLL_LNG = 180.0
    const val MAP_DEFAULT_LAT = -6.8915
    const val MAP_DEFAULT_LNG = 107.6107
}
