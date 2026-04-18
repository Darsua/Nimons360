package com.nimons360.app.data.repository

import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.domain.model.Family
import com.nimons360.app.domain.model.FamilyDetail
import com.nimons360.app.domain.model.MyFamily

interface FamilyRepository {
    suspend fun getAllFamilies(): Result<List<Family>>
    suspend fun getMyFamilies(): Result<List<MyFamily>>
    suspend fun discoverFamilies(): Result<List<DiscoverFamily>>
    suspend fun getFamilyDetail(familyId: Int): Result<FamilyDetail>
    suspend fun createFamily(name: String, iconUrl: String): Result<FamilyDetail>
    suspend fun joinFamily(familyId: Int, familyCode: String): Result<Boolean>
    suspend fun leaveFamily(familyId: Int): Result<Boolean>
}
