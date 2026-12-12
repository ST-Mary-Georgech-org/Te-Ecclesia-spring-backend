package org.teEcclesia.identity.attendance.repository

import org.springframework.data.domain.Page
import org.springframework.data.domain.Pageable
import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.identity.attendance.entity.ServiceEvent
import org.teEcclesia.identity.attendance.repository.projection.AttendanceExportEventProjection
import org.teEcclesia.identity.attendance.repository.projection.ServiceEventDetailsProjection
import org.teEcclesia.identity.attendance.repository.projection.ServiceEventSearchProjection
import java.time.LocalDate

interface ServiceEventRepository : JpaRepository<ServiceEvent, Long> {
    @Query(
        value = """
            SELECT 
                se.id AS id,
                se.serviceId AS serviceId,
                se.name AS name,
                se.eventDate AS eventDate,
                se.startTime AS startTime,
                se.endTime AS endTime,
                se.createdAt AS createdAt,
                se.repeatedEventId AS repeatedEventId,
                COUNT(ea.id) AS attendeeCount
            FROM ServiceEvent se
            LEFT JOIN EventAttendee ea ON ea.eventId = se.id
            WHERE se.serviceId = :serviceId
            GROUP BY se.id, se.serviceId, se.name, se.eventDate, se.startTime, se.endTime, se.createdAt , se.repeatedEventId 
            ORDER BY se.eventDate DESC, se.startTime DESC
        """,
        countQuery = "SELECT COUNT(se) FROM ServiceEvent se WHERE se.serviceId = :serviceId"
    )
    fun findEventsWithAttendeeCountByServiceId(
        @Param("serviceId") serviceId: Long,
        pageable: Pageable
    ): Page<ServiceEventDetailsProjection>

    @Query(
        value = """
            SELECT
                se.id AS id,
                se.serviceId AS serviceId,
                cs.name AS serviceName,
                se.name AS name,
                se.eventDate AS eventDate,
                se.startTime AS startTime,
                se.endTime AS endTime,
                COUNT(ea.id) AS attendeeCount
            FROM ServiceEvent se
            JOIN ChurchService cs ON cs.id = se.serviceId
            LEFT JOIN EventAttendee ea ON ea.eventId = se.id
            WHERE cs.deleted = false
              AND (:serviceId = -1L OR se.serviceId = :serviceId)
              AND (:filterManagedServices = false OR se.serviceId IN :managedServiceIds)
              AND se.eventDate >= :fromDate
              AND se.eventDate <= :toDate
              AND (:query = '' OR LOWER(COALESCE(se.name, '')) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(cs.name) LIKE LOWER(CONCAT('%', :query, '%')))
            GROUP BY se.id, se.serviceId, cs.name, se.name, se.eventDate, se.startTime, se.endTime
            ORDER BY se.eventDate DESC, se.startTime DESC
        """,
        countQuery = """
            SELECT COUNT(se.id)
            FROM ServiceEvent se
            JOIN ChurchService cs ON cs.id = se.serviceId
            WHERE cs.deleted = false
              AND (:serviceId = -1L OR se.serviceId = :serviceId)
              AND (:filterManagedServices = false OR se.serviceId IN :managedServiceIds)
              AND se.eventDate >= :fromDate
              AND se.eventDate <= :toDate
              AND (:query = '' OR LOWER(COALESCE(se.name, '')) LIKE LOWER(CONCAT('%', :query, '%'))
                   OR LOWER(cs.name) LIKE LOWER(CONCAT('%', :query, '%')))
        """
    )
    fun searchEvents(
        @Param("query") query: String,
        @Param("serviceId") serviceId: Long,
        @Param("fromDate") fromDate: LocalDate,
        @Param("toDate") toDate: LocalDate,
        @Param("filterManagedServices") filterManagedServices: Boolean,
        @Param("managedServiceIds") managedServiceIds: Collection<Long>,
        pageable: Pageable
    ): Page<ServiceEventSearchProjection>

    @Query(
        """
            SELECT
                se.id AS id,
                se.serviceId AS serviceId,
                cs.name AS serviceName,
                se.name AS name,
                se.eventDate AS eventDate,
                se.startTime AS startTime
            FROM ServiceEvent se
            JOIN ChurchService cs ON cs.id = se.serviceId
            WHERE cs.deleted = false
              AND se.serviceId = :serviceId
              AND se.eventDate >= :fromDate
              AND se.eventDate <= :toDate
            ORDER BY se.eventDate ASC, se.startTime ASC, se.id ASC
        """
    )
    fun findExportEventsByServiceId(
        @Param("serviceId") serviceId: Long,
        @Param("fromDate") fromDate: LocalDate,
        @Param("toDate") toDate: LocalDate,
        pageable: Pageable
    ): List<AttendanceExportEventProjection>

    @Query(
        """
            SELECT
                se.id AS id,
                se.serviceId AS serviceId,
                cs.name AS serviceName,
                se.name AS name,
                se.eventDate AS eventDate,
                se.startTime AS startTime
            FROM ServiceEvent se
            JOIN ChurchService cs ON cs.id = se.serviceId
            WHERE cs.deleted = false
              AND se.id IN :eventIds
            ORDER BY se.eventDate ASC, se.startTime ASC, se.id ASC
        """
    )
    fun findExportEventsByIdIn(
        @Param("eventIds") eventIds: Collection<Long>
    ): List<AttendanceExportEventProjection>

    @Query(
        """
            SELECT
                se.id AS id,
                se.serviceId AS serviceId,
                cs.name AS serviceName,
                se.name AS name,
                se.eventDate AS eventDate,
                se.startTime AS startTime,
                se.endTime AS endTime,
                0L AS attendeeCount
            FROM ServiceEvent se
            JOIN ChurchService cs ON cs.id = se.serviceId
            WHERE se.id IN :ids
            ORDER BY se.eventDate DESC, se.startTime DESC
        """
    )
    fun findSearchDetailsByIdIn(
        @Param("ids") ids: Collection<Long>
    ): List<ServiceEventSearchProjection>

    fun findByRepeatedEventIdAndEventDate(
        repeatedEventId: Long,
        eventDate: LocalDate
    ): ServiceEvent?

    fun findAllByServiceIdOrderByEventDateDescStartTimeDesc(serviceId: Long, pageable: Pageable): Page<ServiceEvent>
    fun findAllByServiceIdOrderByEventDateDescStartTimeDesc(serviceId: Long): List<ServiceEvent>
}
