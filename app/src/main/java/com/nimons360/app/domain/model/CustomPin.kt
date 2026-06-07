package com.nimons360.app.domain.model

data class CustomPin(
    val id: String,
    val displayName: String,
    val url: String,
)

object CustomPinCatalog {
    const val DEFAULT_PIN_ID = "avatar"

    val downloadablePins = listOf(
        CustomPin(
            id = "lizard",
            displayName = "Lizard",
            url = "https://mad.labpro.hmif.dev/assets/pin/lizard.png",
        ),
        CustomPin(
            id = "moon",
            displayName = "Moon",
            url = "https://mad.labpro.hmif.dev/assets/pin/moon.png",
        ),
        CustomPin(
            id = "redpin",
            displayName = "Pin Point",
            url = "https://mad.labpro.hmif.dev/assets/pin/redpin.png",
        ),
        CustomPin(
            id = "smile",
            displayName = "Smile",
            url = "https://mad.labpro.hmif.dev/assets/pin/smile.png",
        ),
        CustomPin(
            id = "star",
            displayName = "Star",
            url = "https://mad.labpro.hmif.dev/assets/pin/star.png",
        ),
    )

    fun find(pinId: String): CustomPin? =
        downloadablePins.firstOrNull { it.id == pinId }
}
