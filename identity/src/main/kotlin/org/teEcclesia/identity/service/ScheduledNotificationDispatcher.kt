package org.teEcclesia.identity.service

import org.springframework.scheduling.annotation.Scheduled
import org.springframework.stereotype.Component

@Component
class ScheduledNotificationDispatcher(
    private val scheduledNotificationService: ScheduledNotificationService
) {
    @Scheduled(fixedDelay = 60_000)
    fun dispatchDueNotifications() {
        scheduledNotificationService.processDueNotifications()
    }
}
