package com.nimons360.app.data.repository

import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.domain.model.MyFamily

interface FamilyRepository {
    suspend fun getMyFamilies(): Result<List<MyFamily>>
    suspend fun discoverFamilies(): Result<List<DiscoverFamily>>
}
