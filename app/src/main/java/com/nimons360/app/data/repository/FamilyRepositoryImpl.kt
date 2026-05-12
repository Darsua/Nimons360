package com.nimons360.app.data.repository

import com.nimons360.app.data.remote.api.Nimons360Api
import com.nimons360.app.data.remote.dto.DiscoverFamilyDto
import com.nimons360.app.data.remote.dto.FamilyDetailDto
import com.nimons360.app.data.remote.dto.FamilyDto
import com.nimons360.app.data.remote.dto.JoinFamilyRequest
import com.nimons360.app.data.remote.dto.LeaveFamilyRequest
import com.nimons360.app.data.remote.dto.MyFamilyDto
import com.nimons360.app.domain.model.DiscoverFamily
import com.nimons360.app.domain.model.Family
import com.nimons360.app.domain.model.FamilyDetail
import com.nimons360.app.domain.model.FamilyMember
import com.nimons360.app.domain.model.MemberAvatar
import com.nimons360.app.domain.model.MyFamily
import com.nimons360.app.util.Constants
import com.nimons360.app.util.safeApiCall
import javax.inject.Inject

private fun String?.toAbsoluteImageUrl(): String? =
    this?.let { if (it.startsWith("/")) "${Constants.BASE_URL.trimEnd('/')}$it" else it }

class FamilyRepositoryImpl @Inject constructor(
    private val api: Nimons360Api
) : FamilyRepository {

    override suspend fun getAllFamilies(): Result<List<Family>> = safeApiCall {
        api.getAllFamilies().data.map { it.toDomain() }
    }

    override suspend fun getMyFamilies(): Result<List<MyFamily>> = safeApiCall {
        api.getMyFamilies().data.map { it.toDomain() }
    }

    override suspend fun discoverFamilies(): Result<List<DiscoverFamily>> = safeApiCall {
        api.discoverFamilies().data.map { it.toDomain() }
    }

    override suspend fun getFamilyDetail(familyId: Int): Result<FamilyDetail> = safeApiCall {
        api.getFamilyDetail(familyId).data.toDomain()
    }

    override suspend fun createFamily(name: String, iconUrl: String): Result<FamilyDetail> = safeApiCall {
        api.createFamily(com.nimons360.app.data.remote.dto.CreateFamilyRequest(name, iconUrl)).data.toDomain()
    }

    override suspend fun joinFamily(familyId: Int, familyCode: String): Result<Boolean> = safeApiCall {
        api.joinFamily(JoinFamilyRequest(familyId, familyCode)).data.joined
    }

    override suspend fun leaveFamily(familyId: Int): Result<Boolean> = safeApiCall {
        api.leaveFamily(LeaveFamilyRequest(familyId)).data.left
    }

    private fun MyFamilyDto.toDomain() = MyFamily(
        id = id,
        name = name,
        iconUrl = iconUrl,
        familyCode = familyCode,
        memberCount = members.size,
        memberAvatars = members.map { MemberAvatar(it.fullName, it.profileImageUrl.toAbsoluteImageUrl()) },
    )

    private fun DiscoverFamilyDto.toDomain() = DiscoverFamily(
        id = id,
        name = name,
        iconUrl = iconUrl,
        memberCount = members.size,
        memberAvatars = members.map { MemberAvatar(it.fullName, it.profileImageUrl.toAbsoluteImageUrl()) },
    )

    private fun FamilyDetailDto.toDomain() = FamilyDetail(
        id = id,
        name = name,
        iconUrl = iconUrl,
        isMember = isMember,
        familyCode = familyCode,
        createdAt = createdAt,
        members = members.map {
            FamilyMember(
                id = it.id,
                fullName = it.fullName,
                email = it.email,
                joinedAt = it.joinedAt,
                profileImageUrl = it.profileImageUrl.toAbsoluteImageUrl(),
            )
        },
    )

    private fun FamilyDto.toDomain() = Family(
        id = id,
        name = name,
        iconUrl = iconUrl
    )
}
