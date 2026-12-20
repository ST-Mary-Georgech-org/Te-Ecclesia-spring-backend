package org.teEcclesia.identity.service

import org.slf4j.LoggerFactory
import org.springframework.boot.context.event.ApplicationReadyEvent
import org.springframework.context.event.EventListener
import org.springframework.scheduling.TaskScheduler
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component
import org.springframework.transaction.event.TransactionPhase
import org.springframework.transaction.event.TransactionalEventListener
import java.time.Duration
import java.time.Instant
import java.util.concurrent.ScheduledFuture

@Component
class ScheduledNotificationDispatcher(
    private val scheduledNotificationService: ScheduledNotificationService,
    private val taskScheduler: TaskScheduler
) {
    private val log = LoggerFactory.getLogger(ScheduledNotificationDispatcher::class.java)
    private val lock = Any()
    private var scheduledFuture: ScheduledFuture<*>? = null
    private var consecutiveFailures: Int = 0

    @EventListener(ApplicationReadyEvent::class)
    fun onApplicationReady() {
        rescheduleNext(resetFailures = true)
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    fun onScheduleChanged(event: ScheduledNotificationChangedEvent) {
        rescheduleNext(resetFailures = true)
    }

    @Scheduled(cron = "0 0 0 * * *")
    fun midnightSafetyNetResync() {
        rescheduleNext(resetFailures = true)
    }

    fun rescheduleNext(resetFailures: Boolean = false) {
        val nextRunAt = try {
            scheduledNotificationService.findEarliestNextRunAt()
        } catch (e: Exception) {
            log.error("Failed to query next scheduled notification run time: ${e.message}", e)
            scheduleRetryOnFailure()
            return
        }

        synchronized(lock) {
            if (resetFailures) {
                consecutiveFailures = 0
            }
            scheduledFuture?.cancel(false)
            if (nextRunAt == null) {
                scheduledFuture = null
                return
            }
            val now = Instant.now()
            val targetTime = if (nextRunAt.isAfter(now)) nextRunAt else now
            scheduledFuture = taskScheduler.schedule(::executeAndReschedule, targetTime)
        }
    }

    private fun executeAndReschedule() {
        val allSucceeded = try {
            scheduledNotificationService.processDueNotifications()
        } catch (e: Exception) {
            log.error("Failed to dispatch due scheduled notifications: ${e.message}", e)
            false
        }

        if (allSucceeded) {
            rescheduleNext(resetFailures = true)
        } else {
            scheduleRetryOnFailure()
        }
    }

    private fun scheduleRetryOnFailure() {
        synchronized(lock) {
            scheduledFuture?.cancel(false)
            if (consecutiveFailures >= RETRY_BACKOFF_MINUTES.size) {
                scheduledFuture = null
                log.error("Scheduled notification retries exhausted after $consecutiveFailures attempts; waiting for next change or midnight resync")
                return
            }
            val delayMinutes = RETRY_BACKOFF_MINUTES[consecutiveFailures]
            consecutiveFailures += 1
            val retryAt = Instant.now().plus(Duration.ofMinutes(delayMinutes))
            log.warn("Scheduling notification dispatcher retry #$consecutiveFailures in $delayMinutes minute(s)")
            scheduledFuture = taskScheduler.schedule(::executeAndReschedule, retryAt)
        }
    }

    private companion object {
        val RETRY_BACKOFF_MINUTES = listOf(1L, 5L, 15L)
    }
}
