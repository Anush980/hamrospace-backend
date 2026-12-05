package com.anush.hamrospace.notification.scheduler;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.anush.hamrospace.notification.service.NotificationService;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationDispatchScheduler {

    private final NotificationService notificationService;

    @Scheduled(fixedDelayString = "${app.notification.dispatch-delay-ms:60000}")
    public void dispatchDueNotifications() {
        int dispatched = notificationService.dispatchDueNotifications();
        if (dispatched > 0) {
            log.info("Dispatched {} scheduled notification(s)", dispatched);
        }
    }
}
