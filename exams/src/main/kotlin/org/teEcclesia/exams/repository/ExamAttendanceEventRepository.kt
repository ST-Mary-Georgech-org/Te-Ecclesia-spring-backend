package org.teEcclesia.exams.repository

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import org.springframework.data.repository.query.Param
import org.teEcclesia.exams.entity.ExamAttendanceEvent

interface ExamAttendanceEventRepository : JpaRepository<ExamAttendanceEvent, Long> {
    fun findByExamIdIn(examIds: Collection<Long>): List<ExamAttendanceEvent>

    @Query("SELECT eae.eventId FROM ExamAttendanceEvent eae WHERE eae.exam.id = :examId")
    fun findEventIdsByExamId(@Param("examId") examId: Long): List<Long>

    @Modifying
    @Query("DELETE FROM ExamAttendanceEvent eae WHERE eae.exam.id = :examId")
    fun deleteByExamId(@Param("examId") examId: Long)
}
