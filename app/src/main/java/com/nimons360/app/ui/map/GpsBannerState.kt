package com.nimons360.app.ui.map

sealed class GpsBannerState {
    data object Hidden : GpsBannerState()
    data object OffNoLocation : GpsBannerState()
    data object OffHasLocation : GpsBannerState()
}
