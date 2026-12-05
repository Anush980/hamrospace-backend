package com.anush.hamrospace.notification.push;

import java.util.List;

public interface PushNotificationSender {

    void sendToTokens(List<String> tokens, PushMessage message);

    boolean isEnabled();
}
