package org.teEcclesia.identity.service

import com.google.common.truth.Truth.assertThat
import io.mockk.every
import io.mockk.mockk
import io.mockk.slot
import io.mockk.verify
import org.junit.jupiter.api.Test
import org.springframework.scheduling.TaskScheduler
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledFuture

class ScheduledNotificationDispatcherTest {

    private val scheduledNotificationService = mockk<ScheduledNotificationService>()
    private val taskScheduler = mockk<TaskScheduler>()
    private val dispatcher = ScheduledNotificationDispatcher(
        scheduledNotificationService = scheduledNotificationService,
        taskScheduler = taskScheduler
    )

    @Test
    fun `rescheduleNext does not schedule anything when no active notifications exist`() {
        every { scheduledNotificationService.findEarliestNextRunAt() } returns null

        dispatcher.onApplicationReady()

        verify(exactly = 0) { taskScheduler.schedule(any(), any<Instant>()) }
    }

    @Test
    fun `rescheduleNext cancels previous task and schedules new earliest instant`() {
        val firstRun = Instant.now().plusSeconds(3600)
        val secondRun = Instant.now().plusSeconds(1800)
        val firstFuture = mockk<ScheduledFuture<Any>>(relaxed = true)
        val secondFuture = mockk<ScheduledFuture<Any>>(relaxed = true)

        every { scheduledNotificationService.findEarliestNextRunAt() } returnsMany listOf(firstRun, secondRun)
        every { taskScheduler.schedule(any(), firstRun) } returns firstFuture
        every { taskScheduler.schedule(any(), secondRun) } returns secondFuture

        dispatcher.onApplicationReady()
        dispatcher.onScheduleChanged(ScheduledNotificationChangedEvent)

        verify(exactly = 1) { firstFuture.cancel(false) }
        verify(exactly = 1) { taskScheduler.schedule(any(), secondRun) }
    }

    @Test
    fun `executeAndReschedule processes due notifications and reschedules next run`() {
        val firstRun = Instant.now().plusSeconds(60)
        val nextRun = Instant.now().plusSeconds(7200)
        val runnableSlot = slot<Runnable>()
        val future = mockk<ScheduledFuture<Any>>(relaxed = true)

        every { scheduledNotificationService.findEarliestNextRunAt() } returnsMany listOf(firstRun, nextRun)
        every { scheduledNotificationService.processDueNotifications() } returns true
        every { taskScheduler.schedule(capture(runnableSlot), firstRun) } returns future
        every { taskScheduler.schedule(any(), nextRun) } returns future

        dispatcher.onApplicationReady()
        runnableSlot.captured.run()

        verify(exactly = 1) { scheduledNotificationService.processDueNotifications() }
        verify(exactly = 1) { taskScheduler.schedule(any(), nextRun) }
    }

    @Test
    fun `transient failure uses 1m 5m 15m backoff and stops after 3 retries until reset`() {
        val scheduledInstants = mutableListOf<Instant>()
        val runnableSlot = slot<Runnable>()
        val future = mockk<ScheduledFuture<Any>>(relaxed = true)

        every { scheduledNotificationService.findEarliestNextRunAt() } throws RuntimeException("Neon cold start")
        every { taskScheduler.schedule(capture(runnableSlot), capture(scheduledInstants)) } returns future

        val before1 = Instant.now()
        dispatcher.onApplicationReady()
        assertThat(scheduledInstants).hasSize(1)
        assertThat(Duration.between(before1, scheduledInstants[0]).toSeconds()).isAtLeast(55)
        assertThat(Duration.between(before1, scheduledInstants[0]).toSeconds()).isAtMost(65)

        every { scheduledNotificationService.processDueNotifications() } throws RuntimeException("Still waking")
        val before2 = Instant.now()
        runnableSlot.captured.run()
        assertThat(scheduledInstants).hasSize(2)
        assertThat(Duration.between(before2, scheduledInstants[1]).toMinutes()).isIn(4L..5L)

        val before3 = Instant.now()
        runnableSlot.captured.run()
        assertThat(scheduledInstants).hasSize(3)
        assertThat(Duration.between(before3, scheduledInstants[2]).toMinutes()).isIn(14L..15L)

        runnableSlot.captured.run()
        assertThat(scheduledInstants).hasSize(3)

        val recoveredRun = Instant.now().plusSeconds(3600)
        every { scheduledNotificationService.findEarliestNextRunAt() } returns recoveredRun
        dispatcher.midnightSafetyNetResync()
        assertThat(scheduledInstants).hasSize(4)
        assertThat(scheduledInstants[3]).isEqualTo(recoveredRun)
    }
}
