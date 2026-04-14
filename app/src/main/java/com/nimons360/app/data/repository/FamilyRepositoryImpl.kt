package com.nimons360.app.data.repository

import com.nimons360.app.data.remote.api.Nimons360Api
import com.nimons360.app.data.remote.dto.DiscoverFamilyDto
import com.nimons360.app.data.remote.dto.MyFamilyDto
import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.util.safeApiCall
import javax.inject.Inject

class FamilyRepositoryImpl @Inject constructor(
    private val api: Nimons360Api
) : FamilyRepository {

    override suspend fun getMyFamilies(): Result<List<MyFamily>> = safeApiCall {
        api.getMyFamilies().data.map { it.toDomain() }
    }

    override suspend fun discoverFamilies(): Result<List<DiscoverFamily>> = safeApiCall {
        api.discoverFamilies().data.map { it.toDomain() }
    }

    private fun MyFamilyDto.toDomain() = MyFamily(
        id = id,
        name = name,
        iconUrl = iconUrl,
        familyCode = familyCode,
        memberCount = members.size,
        memberNames = members.map { it.fullName }
    )

    private fun DiscoverFamilyDto.toDomain() = DiscoverFamily(
        id = id,
        name = name,
        iconUrl = iconUrl,
        memberCount = members.size,
        memberNames = members.map { it.fullName }
    )
}
