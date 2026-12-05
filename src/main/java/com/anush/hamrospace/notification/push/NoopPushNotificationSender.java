package com.anush.hamrospace.notification.push;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

import lombok.extern.slf4j.Slf4j;

@Component
@ConditionalOnProperty(name = "app.push.enabled", havingValue = "false", matchIfMissing = true)
@Slf4j
public class NoopPushNotificationSender implements PushNotificationSender {

    @Override
    public void sendToTokens(List<String> tokens, PushMessage message) {
        if (tokens == null || tokens.isEmpty()) {
            return;
        }
        log.debug("Push disabled; skipping {} token(s) for '{}'", tokens.size(), message.title());
    }

    @Override
    public boolean isEnabled() {
        return false;
    }
}
