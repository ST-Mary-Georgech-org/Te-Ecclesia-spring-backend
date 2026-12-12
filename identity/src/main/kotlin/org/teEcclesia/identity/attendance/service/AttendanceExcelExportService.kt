package org.teEcclesia.identity.attendance.service

import org.apache.poi.ss.usermodel.BorderStyle
import org.apache.poi.ss.usermodel.CellStyle
import org.apache.poi.ss.usermodel.FillPatternType
import org.apache.poi.ss.usermodel.HorizontalAlignment
import org.apache.poi.ss.usermodel.IndexedColors
import org.apache.poi.ss.usermodel.VerticalAlignment
import org.apache.poi.xssf.streaming.SXSSFSheet
import org.apache.poi.xssf.streaming.SXSSFWorkbook
import org.springframework.context.i18n.LocaleContextHolder
import org.springframework.data.domain.PageRequest
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import org.teEcclesia.identity.attendance.dto.AttendanceExportRequest
import org.teEcclesia.identity.attendance.enums.AttendanceExportAudience
import org.teEcclesia.identity.attendance.enums.AttendanceExportScope
import org.teEcclesia.identity.attendance.repository.ChurchServiceRepository
import org.teEcclesia.identity.attendance.repository.EventAttendeeRepository
import org.teEcclesia.identity.attendance.repository.ServiceEventRepository
import org.teEcclesia.identity.attendance.repository.projection.AttendanceExportEventProjection
import org.teEcclesia.identity.attendance.repository.projection.AttendanceExportUserProjection
import org.teEcclesia.identity.entity.enums.UserRole
import org.teEcclesia.identity.entity.enums.UserStatus
import org.teEcclesia.identity.exception.InvalidAttendanceExportException
import org.teEcclesia.identity.exception.ResourceNotFoundException
import org.teEcclesia.identity.exception.UnauthorizedException
import org.teEcclesia.identity.repository.UserRepository
import org.teEcclesia.identity.security.SecurityContextUtils
import java.io.OutputStream
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

@Service
class AttendanceExcelExportService(
    private val churchServiceRepository: ChurchServiceRepository,
    private val serviceEventRepository: ServiceEventRepository,
    private val eventAttendeeRepository: EventAttendeeRepository,
    private val userRepository: UserRepository
) {

    @Transactional(readOnly = true)
    fun prepareExport(callerId: UUID, request: AttendanceExportRequest): PreparedAttendanceExport {
        val callerRole = SecurityContextUtils.getCurrentUserRole()
        if (callerRole != UserRole.ADMIN && callerRole != UserRole.KHADEM) {
            throw UnauthorizedException("error.auth.unauthorized")
        }

        if (request.fromDate != null && request.toDate != null && request.fromDate.isAfter(request.toDate)) {
            throw InvalidAttendanceExportException("error.attendance.export_invalid_date_range")
        }

        val events = when (request.scope) {
            AttendanceExportScope.FULL_SERVICE -> resolveFullServiceEvents(callerId, callerRole, request)
            AttendanceExportScope.SELECTED_EVENTS -> resolveSelectedEvents(callerId, callerRole, request)
        }

        return PreparedAttendanceExport(events = events, request = request)
    }

    @Transactional(readOnly = true)
    fun writeExport(
        prepared: PreparedAttendanceExport,
        outputStream: OutputStream,
        chunkSize: Int = PAGE_CHUNK_SIZE
    ) {
        val events = prepared.events
        val eventIds = events.map { it.getId() }
        val isMultiService = events.map { it.getServiceId() }.distinct().size > 1
        val isEn = LocaleContextHolder.getLocale().language.startsWith("en", ignoreCase = true)

        val roles = prepared.request.roles?.distinct().orEmpty()
        val stageIds = prepared.request.educationalStageIds?.distinct().orEmpty()
        val yearIds = prepared.request.educationalYearIds?.distinct().orEmpty()
        val filterRoles = roles.isNotEmpty()
        val filterStages = stageIds.isNotEmpty()
        val filterYears = yearIds.isNotEmpty()
        val effectiveRoles = if (filterRoles) roles else listOf(UserRole.MAKHDOOM)
        val effectiveStageIds = if (filterStages) stageIds else listOf(-1L)
        val effectiveYearIds = if (filterYears) yearIds else listOf(-1L)

        val workbook = SXSSFWorkbook(100)
        try {
            val headerStyle = createHeaderStyle(workbook)
            val presentStyle = createPresentStyle(workbook)
            val totalRowStyle = createTotalRowStyle(workbook)
            val centeredStyle = createCenteredStyle(workbook)

            val sheet = workbook.createSheet("الحضور والغياب")
            sheet.isRightToLeft = true
            sheet.createFreezePane(6, 1)

            writeHeaderRow(sheet, events, isMultiService, headerStyle)
            setColumnWidths(sheet, events.size)

            val eventCounts = IntArray(events.size)
            var rowIndex = 1
            var totalUsers = 0
            var grandTotalAttended = 0
            var pageNumber = 0

            do {
                val pageable = PageRequest.of(pageNumber, chunkSize)
                val page = when (prepared.request.audience) {
                    AttendanceExportAudience.ATTENDEES_ONLY -> eventAttendeeRepository.findExportUsersAttendeesOnly(
                        eventIds = eventIds,
                        activeStatus = UserStatus.APPROVED,
                        filterRoles = filterRoles,
                        roles = effectiveRoles,
                        filterStages = filterStages,
                        stageIds = effectiveStageIds,
                        filterYears = filterYears,
                        yearIds = effectiveYearIds,
                        pageable = pageable
                    )
                    AttendanceExportAudience.ALL_MATCHING_USERS -> userRepository.findExportUsersAllMatching(
                        activeStatus = UserStatus.APPROVED,
                        filterRoles = filterRoles,
                        roles = effectiveRoles,
                        filterStages = filterStages,
                        stageIds = effectiveStageIds,
                        filterYears = filterYears,
                        yearIds = effectiveYearIds,
                        pageable = pageable
                    )
                }

                if (page.isEmpty) {
                    break
                }

                val remaining = MAX_EXPORT_ROWS - totalUsers
                val users = if (page.content.size > remaining) page.content.take(remaining) else page.content
                val chunkUserIds = users.map { it.getUserId() }
                val attendedByUser = eventAttendeeRepository.findAttendancePairs(eventIds, chunkUserIds)
                    .groupBy({ it.getUserId() }, { it.getEventId() })
                    .mapValues { it.value.toSet() }

                for (user in users) {
                    val row = sheet.createRow(rowIndex)
                    val indexCell = row.createCell(0)
                    indexCell.setCellValue((totalUsers + 1).toDouble())
                    indexCell.cellStyle = centeredStyle

                    row.createCell(1).setCellValue(user.getCode().orEmpty())
                    row.createCell(2).setCellValue(formatFullName(user))
                    row.createCell(3).setCellValue(formatRole(user.getRole(), isEn))
                    row.createCell(4).setCellValue(resolveStageName(user, isEn))
                    row.createCell(5).setCellValue(resolveYearName(user, isEn))

                    val attendedEvents = attendedByUser[user.getUserId()].orEmpty()
                    var personCount = 0

                    for (i in events.indices) {
                        val cell = row.createCell(6 + i)
                        if (attendedEvents.contains(events[i].getId())) {
                            cell.setCellValue("✓")
                            cell.cellStyle = presentStyle
                            eventCounts[i]++
                            personCount++
                        } else {
                            cell.cellStyle = centeredStyle
                        }
                    }

                    val countCell = row.createCell(6 + events.size)
                    countCell.setCellValue("$personCount / ${events.size}")
                    countCell.cellStyle = centeredStyle

                    val pct = BigDecimal(personCount * 100.0 / events.size)
                        .setScale(1, RoundingMode.HALF_UP)
                        .toDouble()
                    val pctCell = row.createCell(7 + events.size)
                    pctCell.setCellValue(pct)
                    pctCell.cellStyle = centeredStyle

                    grandTotalAttended += personCount
                    totalUsers++
                    rowIndex++
                }

                pageNumber++
            } while (page.hasNext() && totalUsers < MAX_EXPORT_ROWS)

            writeTotalRow(sheet, rowIndex, events.size, eventCounts, totalUsers, grandTotalAttended, totalRowStyle)

            workbook.write(outputStream)
            outputStream.flush()
        } finally {
            workbook.dispose()
            workbook.close()
        }
    }

    private fun resolveFullServiceEvents(
        callerId: UUID,
        callerRole: UserRole?,
        request: AttendanceExportRequest
    ): List<AttendanceExportEventProjection> {
        val serviceId = request.serviceId
            ?: throw InvalidAttendanceExportException("error.attendance.export_scope_required")

        churchServiceRepository.findById(serviceId).orElse(null)
            ?: throw ResourceNotFoundException("error.attendance.service_not_found")

        if (callerRole != UserRole.ADMIN && !churchServiceRepository.isServantResponsibleForService(serviceId, callerId)) {
            throw UnauthorizedException("error.attendance.not_authorized_service")
        }

        val effectiveFrom = request.fromDate ?: LocalDate.of(1900, 1, 1)
        val effectiveTo = request.toDate ?: LocalDate.of(9999, 12, 31)

        val events = serviceEventRepository.findExportEventsByServiceId(
            serviceId = serviceId,
            fromDate = effectiveFrom,
            toDate = effectiveTo,
            pageable = PageRequest.of(0, MAX_EXPORT_EVENTS + 1)
        )

        if (events.isEmpty()) {
            throw InvalidAttendanceExportException("error.attendance.export_no_events")
        }
        if (events.size > MAX_EXPORT_EVENTS) {
            throw InvalidAttendanceExportException("error.attendance.export_too_many_events")
        }

        return events
    }

    private fun resolveSelectedEvents(
        callerId: UUID,
        callerRole: UserRole?,
        request: AttendanceExportRequest
    ): List<AttendanceExportEventProjection> {
        val rawEventIds = request.eventIds?.distinct().orEmpty()
        if (rawEventIds.isEmpty()) {
            throw InvalidAttendanceExportException("error.attendance.export_scope_required")
        }
        if (rawEventIds.size > MAX_EXPORT_EVENTS) {
            throw InvalidAttendanceExportException("error.attendance.export_too_many_events")
        }

        val events = serviceEventRepository.findExportEventsByIdIn(rawEventIds)
        if (events.isEmpty()) {
            throw InvalidAttendanceExportException("error.attendance.export_no_events")
        }

        if (callerRole != UserRole.ADMIN) {
            val distinctServiceIds = events.map { it.getServiceId() }.toSet()
            val managedServiceIds = churchServiceRepository.findManagedServiceIds(callerId, distinctServiceIds)
            if (managedServiceIds.size != distinctServiceIds.size) {
                throw UnauthorizedException("error.attendance.not_authorized_service")
            }
        }

        return events
    }

    private fun writeHeaderRow(
        sheet: SXSSFSheet,
        events: List<AttendanceExportEventProjection>,
        isMultiService: Boolean,
        headerStyle: CellStyle
    ) {
        val headerRow = sheet.createRow(0)
        headerRow.heightInPoints = if (isMultiService) 48f else 36f

        val fixedHeaders = listOf(
            "#",
            "الكود (Code)",
            "الاسم (Name)",
            "الصفة (Role)",
            "المرحلة (Stage)",
            "السنة (Year)"
        )
        fixedHeaders.forEachIndexed { col, title ->
            val cell = headerRow.createCell(col)
            cell.setCellValue(title)
            cell.cellStyle = headerStyle
        }

        events.forEachIndexed { index, event ->
            val dateStr = event.getEventDate().format(DATE_FORMATTER)
            val title = event.getName()?.takeIf { it.isNotBlank() } ?: event.getServiceName()
            val headerText = if (isMultiService) {
                "$dateStr\n${event.getServiceName()}\n$title"
            } else {
                "$dateStr\n$title"
            }
            val cell = headerRow.createCell(6 + index)
            cell.setCellValue(headerText)
            cell.cellStyle = headerStyle
        }

        val countHeader = headerRow.createCell(6 + events.size)
        countHeader.setCellValue("الحضور (Count)")
        countHeader.cellStyle = headerStyle

        val pctHeader = headerRow.createCell(7 + events.size)
        pctHeader.setCellValue("النسبة %")
        pctHeader.cellStyle = headerStyle
    }

    private fun writeTotalRow(
        sheet: SXSSFSheet,
        rowIndex: Int,
        eventCount: Int,
        eventCounts: IntArray,
        totalUsers: Int,
        grandTotalAttended: Int,
        totalRowStyle: CellStyle
    ) {
        val totalRow = sheet.createRow(rowIndex)
        for (col in 0..5) {
            totalRow.createCell(col).cellStyle = totalRowStyle
        }
        totalRow.getCell(2).setCellValue("الإجمالي (Total)")
        totalRow.getCell(3).setCellValue(totalUsers.toDouble())

        for (i in 0 until eventCount) {
            val cell = totalRow.createCell(6 + i)
            cell.setCellValue("${eventCounts[i]} / $totalUsers")
            cell.cellStyle = totalRowStyle
        }

        val totalPossible = totalUsers * eventCount
        val grandCountCell = totalRow.createCell(6 + eventCount)
        grandCountCell.setCellValue("$grandTotalAttended / $totalPossible")
        grandCountCell.cellStyle = totalRowStyle

        val grandPct = if (totalPossible > 0) {
            BigDecimal(grandTotalAttended * 100.0 / totalPossible)
                .setScale(1, RoundingMode.HALF_UP)
                .toDouble()
        } else {
            0.0
        }
        val grandPctCell = totalRow.createCell(7 + eventCount)
        grandPctCell.setCellValue(grandPct)
        grandPctCell.cellStyle = totalRowStyle
    }

    private fun setColumnWidths(sheet: org.apache.poi.xssf.streaming.SXSSFSheet, eventCount: Int) {
        sheet.setColumnWidth(0, 6 * 256)
        sheet.setColumnWidth(1, 14 * 256)
        sheet.setColumnWidth(2, 28 * 256)
        sheet.setColumnWidth(3, 14 * 256)
        sheet.setColumnWidth(4, 20 * 256)
        sheet.setColumnWidth(5, 18 * 256)
        for (i in 0 until eventCount) {
            sheet.setColumnWidth(6 + i, 18 * 256)
        }
        sheet.setColumnWidth(6 + eventCount, 16 * 256)
        sheet.setColumnWidth(7 + eventCount, 12 * 256)
    }

    private fun formatFullName(user: AttendanceExportUserProjection): String {
        return listOf(
            user.getFirstName(),
            user.getSecondName(),
            user.getThirdName(),
            user.getLastName()
        ).filter { it.isNotBlank() }.joinToString(" ")
    }

    private fun formatRole(role: UserRole, isEn: Boolean): String {
        return when (role) {
            UserRole.MAKHDOOM -> if (isEn) "Makhdoom" else "مخدوم"
            UserRole.KHADEM -> if (isEn) "Khadem" else "خادم"
            UserRole.ADMIN -> if (isEn) "Admin" else "مسؤول"
            UserRole.PARENT -> if (isEn) "Parent" else "ولي أمر"
            UserRole.KAHEN -> if (isEn) "Priest" else "كاهن"
            UserRole.GUEST -> if (isEn) "Guest" else "ضيف"
        }
    }

    private fun resolveStageName(user: AttendanceExportUserProjection, isEn: Boolean): String {
        val stageAr = user.getMakhdoomStageAr() ?: user.getKhademStageAr()
        val stageEn = user.getMakhdoomStageEn() ?: user.getKhademStageEn()
        return (if (isEn) stageEn ?: stageAr else stageAr ?: stageEn).orEmpty()
    }

    private fun resolveYearName(user: AttendanceExportUserProjection, isEn: Boolean): String {
        val yearAr = user.getMakhdoomYearAr() ?: user.getKhademYearAr()
        val yearEn = user.getMakhdoomYearEn() ?: user.getKhademYearEn()
        return (if (isEn) yearEn ?: yearAr else yearAr ?: yearEn).orEmpty()
    }

    private fun createHeaderStyle(workbook: SXSSFWorkbook): CellStyle {
        val font = workbook.createFont().apply { bold = true }
        return workbook.createCellStyle().apply {
            setFont(font)
            fillForegroundColor = IndexedColors.GREY_25_PERCENT.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            alignment = HorizontalAlignment.CENTER
            verticalAlignment = VerticalAlignment.CENTER
            wrapText = true
            borderBottom = BorderStyle.THIN
            borderTop = BorderStyle.THIN
            borderLeft = BorderStyle.THIN
            borderRight = BorderStyle.THIN
        }
    }

    private fun createPresentStyle(workbook: SXSSFWorkbook): CellStyle {
        val font = workbook.createFont().apply { bold = true }
        return workbook.createCellStyle().apply {
            setFont(font)
            fillForegroundColor = IndexedColors.LIGHT_GREEN.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            alignment = HorizontalAlignment.CENTER
            verticalAlignment = VerticalAlignment.CENTER
        }
    }

    private fun createTotalRowStyle(workbook: SXSSFWorkbook): CellStyle {
        val font = workbook.createFont().apply { bold = true }
        return workbook.createCellStyle().apply {
            setFont(font)
            fillForegroundColor = IndexedColors.LEMON_CHIFFON.index
            fillPattern = FillPatternType.SOLID_FOREGROUND
            alignment = HorizontalAlignment.CENTER
            verticalAlignment = VerticalAlignment.CENTER
            borderTop = BorderStyle.MEDIUM
            borderBottom = BorderStyle.THIN
        }
    }

    private fun createCenteredStyle(workbook: SXSSFWorkbook): CellStyle {
        return workbook.createCellStyle().apply {
            alignment = HorizontalAlignment.CENTER
            verticalAlignment = VerticalAlignment.CENTER
        }
    }

    companion object {
        const val MAX_EXPORT_EVENTS = 250
        const val MAX_EXPORT_ROWS = 10_000
        const val PAGE_CHUNK_SIZE = 500
        private val DATE_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
    }
}
