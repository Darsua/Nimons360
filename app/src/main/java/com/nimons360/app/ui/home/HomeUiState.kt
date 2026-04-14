package com.nimons360.app.ui.home

import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.domain.model.MyFamily

sealed interface HomeUiState {
    object Loading : HomeUiState
    data class Success(
        val myFamilies: List<MyFamily>,
        val discoverFamilies: List<DiscoverFamily>
    ) : HomeUiState
    data class Error(val message: String) : HomeUiState
}
