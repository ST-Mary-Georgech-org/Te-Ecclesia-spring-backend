package org.teEcclesia.identity.service

import org.springframework.stereotype.Service
import org.teEcclesia.identity.api.dto.request.*
import org.teEcclesia.identity.api.dto.response.LookupResponse
import org.teEcclesia.identity.entity.lookups.*
import org.teEcclesia.identity.exception.DeaconsLevelHasAssignedUsersException
import org.teEcclesia.identity.exception.DeaconsYearHasAssignedUsersException
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.repository.*
import org.springframework.transaction.annotation.Transactional

@Service
@Transactional(readOnly = true)
class ManageLookupService(
    private val areaRepository: AreaRepository,
    private val deaconsSchoolLevelRepository: DeaconsSchoolLevelRepository,
    private val deaconsSchoolYearRepository: DeaconsSchoolYearRepository,
    private val userRepository: UserRepository
) {
    @Transactional
    fun createArea(request: AreaRequest): LookupResponse {
        val area = Area(name = request.name)
        val saved = areaRepository.save(area)
        return LookupResponse(saved.id, saved.name, whatsAppLink = null)
    }

    @Transactional
    fun updateArea(id: Long, request: AreaRequest): LookupResponse {
        val area = areaRepository.findById(id).orElseThrow { ResourceNotFoundException("error.area_not_found") }
        val updated = areaRepository.save(area.copy(name = request.name))
        return LookupResponse(updated.id, updated.name, whatsAppLink = null)
    }

    @Transactional
    fun deleteArea(id: Long) {
        areaRepository.deleteById(id)
    }

    @Transactional
    fun createDeaconsSchoolLevel(request: DeaconsSchoolLevelRequest): LookupResponse {
        val level = DeaconsSchoolLevel(name = request.name)
        val saved = deaconsSchoolLevelRepository.save(level)
        return LookupResponse(saved.id, saved.name, whatsAppLink = null)
    }

    @Transactional
    fun updateDeaconsSchoolLevel(id: Long, request: DeaconsSchoolLevelRequest): LookupResponse {
        val level = deaconsSchoolLevelRepository.findById(id).orElseThrow { ResourceNotFoundException("error.deacons_level_not_found") }
        val updated = deaconsSchoolLevelRepository.save(level.copy(name = request.name))
        return LookupResponse(updated.id, updated.name, whatsAppLink = null)
    }

    @Transactional
    fun deleteDeaconsSchoolLevel(id: Long) {
        val assignedUsersCount = userRepository.countByDeaconsSchoolLevelIdAndDeletedFalse(id)
        if (assignedUsersCount > 0) {
            throw DeaconsLevelHasAssignedUsersException()
        }
        deaconsSchoolLevelRepository.deleteById(id)
    }

    @Transactional
    fun createDeaconsSchoolYear(request: DeaconsSchoolYearRequest): LookupResponse {
        val year = DeaconsSchoolYear(name = request.name)
        val saved = deaconsSchoolYearRepository.save(year)
        return LookupResponse(saved.id, saved.name, whatsAppLink = null)
    }

    @Transactional
    fun updateDeaconsSchoolYear(id: Long, request: DeaconsSchoolYearRequest): LookupResponse {
        val year = deaconsSchoolYearRepository.findById(id).orElseThrow { ResourceNotFoundException("error.deacons_year_not_found") }
        val updated = deaconsSchoolYearRepository.save(year.copy(name = request.name))
        return LookupResponse(updated.id, updated.name, whatsAppLink = null)
    }

    @Transactional
    fun deleteDeaconsSchoolYear(id: Long) {
        val assignedUsersCount = userRepository.countByDeaconsSchoolYearIdAndDeletedFalse(id)
        if (assignedUsersCount > 0) {
            throw DeaconsYearHasAssignedUsersException()
        }
        deaconsSchoolYearRepository.deleteById(id)
    }
}
