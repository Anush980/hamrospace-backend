package com.anush.hamrospace.notification.scheduler;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.anush.hamrospace.notification.service.NotificationService;

@ExtendWith(MockitoExtension.class)
class NotificationDispatchSchedulerTest {

    @Mock
    private NotificationService notificationService;

    @Test
    void dispatchDueNotificationsDelegatesToService() {
        when(notificationService.dispatchDueNotifications()).thenReturn(0);
        NotificationDispatchScheduler scheduler = new NotificationDispatchScheduler(notificationService);

        scheduler.dispatchDueNotifications();

        verify(notificationService).dispatchDueNotifications();
    }
}
