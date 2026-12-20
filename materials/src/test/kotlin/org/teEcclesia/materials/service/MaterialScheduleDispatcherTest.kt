package org.teEcclesia.materials.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.justRun
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.scheduling.TaskScheduler
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledFuture

class MaterialScheduleDispatcherTest {

    private val materialSchedulerService = mockk<MaterialSchedulerService>()
    private val taskScheduler = mockk<TaskScheduler>()
    private val dispatcher = MaterialScheduleDispatcher(
        materialSchedulerService = materialSchedulerService,
        taskScheduler = taskScheduler
    )

    @Test
    fun `rescheduleNext does not schedule anything when no scheduled materials exist`() {
        every { materialSchedulerService.findEarliestScheduledPublishAt() } returns null

        dispatcher.onApplicationReady()

        verify(exactly = 0) { taskScheduler.schedule(any(), any<Instant>()) }
    }

    @Test
    fun `executeAndReschedule publishes due materials and reschedules next run`() {
        val firstRun = Instant.now().plusSeconds(60)
        val nextRun = Instant.now().plusSeconds(7200)
        val runnableSlot = slot<Runnable>()
        val future = mockk<ScheduledFuture<Any>>(relaxed = true)

        every { materialSchedulerService.findEarliestScheduledPublishAt() } returnsMany listOf(firstRun, nextRun)
        justRun { materialSchedulerService.publishDueScheduledMaterials() }
        every { taskScheduler.schedule(capture(runnableSlot), firstRun) } returns future
        every { taskScheduler.schedule(any(), nextRun) } returns future

        dispatcher.onApplicationReady()
        runnableSlot.captured.run()

        verify(exactly = 1) { materialSchedulerService.publishDueScheduledMaterials() }
        verify(exactly = 1) { taskScheduler.schedule(any(), nextRun) }
    }

    @Test
    fun `transient failure uses 1m 5m 15m backoff and stops after 3 retries`() {
        val scheduledInstants = mutableListOf<Instant>()
        val runnableSlot = slot<Runnable>()
        val future = mockk<ScheduledFuture<Any>>(relaxed = true)

        every { materialSchedulerService.findEarliestScheduledPublishAt() } returns Instant.now().plusSeconds(30)
        every { materialSchedulerService.publishDueScheduledMaterials() } throws RuntimeException("DB timeout")
        every { taskScheduler.schedule(capture(runnableSlot), capture(scheduledInstants)) } returns future

        dispatcher.onApplicationReady()
        assertThat(scheduledInstants).hasSize(1)

        val before1 = Instant.now()
        runnableSlot.captured.run()
        assertThat(scheduledInstants).hasSize(2)
        assertThat(Duration.between(before1, scheduledInstants[1]).toSeconds()).isIn(55L..65L)

        val before2 = Instant.now()
        runnableSlot.captured.run()
        assertThat(scheduledInstants).hasSize(3)
        assertThat(Duration.between(before2, scheduledInstants[2]).toMinutes()).isIn(4L..5L)

        val before3 = Instant.now()
        runnableSlot.captured.run()
        assertThat(scheduledInstants).hasSize(4)
        assertThat(Duration.between(before3, scheduledInstants[3]).toMinutes()).isIn(14L..15L)

        runnableSlot.captured.run()
        assertThat(scheduledInstants).hasSize(4)
    }
}
