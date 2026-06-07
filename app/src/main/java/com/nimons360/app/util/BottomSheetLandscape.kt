package com.nimons360.app.util

import android.content.res.Configuration
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog

fun BottomSheetDialog.expandForLandscape(minHeightRatio: Float = 0.72f) {
    if (context.resources.configuration.orientation != Configuration.ORIENTATION_LANDSCAPE) {
        return
    }

    val bottomSheet = findViewById<ViewGroup>(
        com.google.android.material.R.id.design_bottom_sheet
    ) ?: return
    val minimumHeight = (context.resources.displayMetrics.heightPixels * minHeightRatio)
        .toInt()

    bottomSheet.minimumHeight = minimumHeight
    behavior.apply {
        isFitToContents = true
        skipCollapsed = true
        peekHeight = minimumHeight
        state = BottomSheetBehavior.STATE_EXPANDED
    }
    bottomSheet.requestLayout()
}
