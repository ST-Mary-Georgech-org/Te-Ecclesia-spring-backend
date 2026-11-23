package org.teEcclesia.identity.service

import org.springframework.data.domain.Page
import org.springframework.data.domain.PageImpl
import org.springframework.data.domain.Pageable
import org.springframework.stereotype.Service
import org.teEcclesia.identity.api.dto.request.*
import org.teEcclesia.identity.api.dto.response.LookupResponse
import org.teEcclesia.identity.entity.KhademProfile
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.lookups.*
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.*
import org.teEcclesia.identity.security.SecurityContextUtils
import org.springframework.transaction.annotation.Transactional
import java.util.*

@Service
@Transactional(readOnly = true)
class LookupService(
    private val rankRepository: RankRepository,
    private val educationalStageRepository: EducationalStageRepository,
    private val educationalYearRepository: EducationalYearRepository,
    private val areaRepository: AreaRepository,
    private val userRepository: UserRepository,
    private val deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository,
    private val deaconsSchoolYearRepository: DeaconsSchoolYearRepository
) {
    fun getDeaconsSchoolLevels(query: String?, pageable: Pageable): Page<LookupResponse> {
        val page = if (!query.isNullOrBlank()) {
            deaconsSchoolLevelRepository.searchLevels(query.trim(), pageable)
        } else {
            deaconsSchoolLevelRepository.findAll(pageable)
        }
        return page.map { LookupResponse(it.id, it.name, whatsAppLink = null) }
    }

    fun getDeaconsSchoolYears(query: String?, pageable: Pageable): Page<LookupResponse> {
        val page = if (!query.isNullOrBlank()) {
            deaconsSchoolYearRepository.searchYears(query.trim(), pageable)
        } else {
            deaconsSchoolYearRepository.findAll(pageable)
        }
        return page.map { LookupResponse(it.id, it.name, whatsAppLink = null) }
    }
    fun getRanks(lang: String, pageable: Pageable): Page<LookupResponse> = rankRepository.findAll(pageable).map {
        LookupResponse(it.id, if (lang.startsWith("en", ignoreCase = true)) it.nameEn else it.nameAr, whatsAppLink = null)
    }

    fun getEducationalStages(
        lang: String,
        userId: UUID?,
        forRole: UserRole?,
        pageable: Pageable
    ): Page<LookupResponse> {
        val tokenRole = SecurityContextUtils.getCurrentUserRole()
        val effectiveRole = forRole ?: tokenRole
        val user = if (forRole == null && userId != null && (tokenRole == null || tokenRole == UserRole.KHADEM)) {
            userRepository.findProfileById(userId)
        } else {
            null
        }
        val targetRole = effectiveRole ?: user?.role
        val khademProfile = user?.khademProfile

        return when {
            forRole == null && targetRole == UserRole.KHADEM && khademProfile != null -> {
                fetchEducationalStagesForKhadem(khademProfile, lang, pageable)
            }
            targetRole == UserRole.KHADEM || targetRole == UserRole.ADMIN || targetRole == UserRole.KAHEN -> {
                fetchEducationalStages(pageable, lang, isKhademOnlyFilter = false)
            }
            else -> {
                fetchEducationalStages(pageable, lang, isKhademOnlyFilter = true)
            }
        }
    }

    private fun fetchEducationalStages(
        pageable: Pageable,
        lang: String,
        isKhademOnlyFilter: Boolean
    ): Page<LookupResponse> {
        val stagesPage = if (isKhademOnlyFilter) {
            educationalStageRepository.findByIsKhademOnlyFalse(pageable)
        } else {
            educationalStageRepository.findAll(pageable)
        }

        return stagesPage.map { stage ->
            LookupResponse(
                id = stage.id,
                name = if (lang.startsWith("en", ignoreCase = true)) stage.nameEn else stage.nameAr,
                subItems = stage.years.map { year ->
                    LookupResponse(
                        id = year.id,
                        name = if (lang.startsWith("en", ignoreCase = true)) year.nameEn else year.nameAr,
                        whatsAppLink = year.whatsAppLink
                    )
                },
                isKhademOnly = stage.isKhademOnly,
                whatsAppLink = null
            )
        }
    }

    private fun fetchEducationalStagesForKhadem(
        khademProfile: KhademProfile,
        lang: String,
        pageable: Pageable
    ): Page<LookupResponse> {
        val responsibleStagesIds = khademProfile.responsibleStages.map { it.id }.toSet()
        val responsibleYearsIds = khademProfile.responsibleYears.map { it.id }.toSet()
        val educationalStages = educationalStageRepository.findByIdIn(responsibleStagesIds)
        val educationalStagesByYears = educationalStageRepository.findByYearsIdIn(responsibleYearsIds)
        val stagesAfterRemoveUnreasonableYearsFromIt = educationalStagesByYears.map { stage ->
            val filteredYears = stage.years.filter { responsibleYearsIds.contains(it.id) }.toMutableList()
            stage.copy(years = filteredYears)
        }

        val filteredStages = (educationalStages + stagesAfterRemoveUnreasonableYearsFromIt).distinctBy { it.id }

        val result = filteredStages.map { stage ->
            val isFullStage = responsibleStagesIds.contains(stage.id)
            LookupResponse(
                id = stage.id,
                name = if (lang.startsWith("en", ignoreCase = true)) stage.nameEn else stage.nameAr,
                subItems = stage.years
                    .filter { isFullStage || responsibleYearsIds.contains(it.id) }
                    .map { year ->
                        LookupResponse(
                            id = year.id,
                            name = if (lang.startsWith("en", ignoreCase = true)) year.nameEn else year.nameAr,
                            whatsAppLink = year.whatsAppLink
                        )
                    },
                isKhademOnly = stage.isKhademOnly,
                whatsAppLink = null
            )
        }
        return PageImpl(result, pageable, result.size.toLong())
    }

    fun getAreas(query: String?, pageable: Pageable): Page<LookupResponse> {
        val cleanQuery = query?.trim()?.takeIf { it.isNotEmpty() }
        val areasPage = if (cleanQuery == null) {
            areaRepository.findAll(pageable)
        } else {
            areaRepository.searchAreas(cleanQuery, pageable)
        }
        return areasPage.map { LookupResponse(it.id, it.name, whatsAppLink = null) }
    }

    @Transactional
    fun createRank(request: RankRequest): LookupResponse {
        val rank = Rank(
            nameAr = request.nameAr,
            nameEn = request.nameEn,
            codeLetter = request.codeLetter,
        )
        val saved = rankRepository.save(rank)
        return LookupResponse(saved.id, saved.nameAr, whatsAppLink = null)
    }

    @Transactional
    fun updateRank(id: Long, request: RankRequest): LookupResponse {
        val rank = rankRepository.findById(id).orElseThrow { ResourceNotFoundException("error.rank_not_found") }
        val updated = rankRepository.save(
            rank.copy(
                nameAr = request.nameAr,
                nameEn = request.nameEn,
                codeLetter = request.codeLetter,
            )
        )
        return LookupResponse(updated.id, updated.nameAr, whatsAppLink = null)
    }

    @Transactional
    fun deleteRank(id: Long) {
        rankRepository.deleteById(id)
    }

    @Transactional
    fun createEducationalStage(request: EducationalStageRequest): LookupResponse {
        val stage = EducationalStage(
            nameAr = request.nameAr,
            nameEn = request.nameEn,
            isKhademOnly = request.isKhademOnly ?: false
        )
        val saved = educationalStageRepository.save(stage)
        return LookupResponse(saved.id, saved.nameAr, isKhademOnly = saved.isKhademOnly, whatsAppLink = null)
    }

    @Transactional
    fun updateEducationalStage(id: Long, request: EducationalStageRequest): LookupResponse {
        val stage = educationalStageRepository.findById(id).orElseThrow { ResourceNotFoundException("error.stage_not_found") }
        val updated = educationalStageRepository.save(
            stage.copy(
                nameAr = request.nameAr,
                nameEn = request.nameEn,
                isKhademOnly = request.isKhademOnly ?: false
            )
        )
        return LookupResponse(updated.id, updated.nameAr, isKhademOnly = updated.isKhademOnly, whatsAppLink = null)
    }

    @Transactional
    fun deleteEducationalStage(id: Long) {
        educationalStageRepository.deleteById(id)
    }

    @Transactional
    fun createEducationalYear(request: EducationalYearRequest): LookupResponse {
        val stage = educationalStageRepository.findById(request.stageId)
            .orElseThrow { ResourceNotFoundException("error.stage_not_found") }
        val year = EducationalYear(
            nameAr = request.nameAr,
            nameEn = request.nameEn,
            stage = stage,
            whatsAppLink = request.whatsAppLink
        )
        val saved = educationalYearRepository.save(year)
        return LookupResponse(saved.id, saved.nameAr, whatsAppLink = saved.whatsAppLink)
    }

    @Transactional
    fun updateEducationalYear(id: Long, request: EducationalYearRequest): LookupResponse {
        val year = educationalYearRepository.findById(id).orElseThrow { ResourceNotFoundException("error.year_not_found") }
        val stage = educationalStageRepository.findById(request.stageId)
            .orElseThrow { ResourceNotFoundException("error.stage_not_found") }
        val updated = educationalYearRepository.save(
            year.copy(
                nameAr = request.nameAr,
                nameEn = request.nameEn,
                stage = stage,
                whatsAppLink = request.whatsAppLink
            )
        )
        return LookupResponse(updated.id, updated.nameAr, whatsAppLink = updated.whatsAppLink)
    }

    @Transactional
    fun deleteEducationalYear(id: Long) {
        educationalYearRepository.deleteById(id)
    }
}
