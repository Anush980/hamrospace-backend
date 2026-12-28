package com.anush.hamrospace.notification.push;

import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.anush.hamrospace.monitoring.MonitoringMetrics;

import io.jsonwebtoken.Jwts;
import lombok.extern.slf4j.Slf4j;

@Component
@ConditionalOnProperty(name = "app.push.enabled", havingValue = "true")
@Slf4j
public class FcmPushNotificationSender implements PushNotificationSender {

    private static final String FCM_SCOPE = "https://www.googleapis.com/auth/firebase.messaging";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String projectId;
    private final String clientEmail;
    private final MonitoringMetrics monitoringMetrics;
    private final String tokenUri;
    private final PrivateKey privateKey;

    private String cachedAccessToken;
    private Instant tokenExpiry = Instant.EPOCH;

    public FcmPushNotificationSender(
            ObjectMapper objectMapper,
            MonitoringMetrics monitoringMetrics,
            @Value("${app.push.fcm.service-account-file}") String serviceAccountFile) {
        this.monitoringMetrics = monitoringMetrics;
        this.restClient = RestClient.builder().build();
        this.objectMapper = objectMapper;
        try {
            JsonNode root = objectMapper.readTree(Files.readString(Path.of(serviceAccountFile)));
            this.projectId = required(root, "project_id");
            this.clientEmail = required(root, "client_email");
            this.tokenUri = root.path("token_uri").asText("https://oauth2.googleapis.com/token");
            this.privateKey = parsePrivateKey(required(root, "private_key"));
            log.info("FCM push sender enabled for project {}", projectId);
        } catch (Exception e) {
            throw new IllegalStateException("Failed to load FCM service account configuration", e);
        }
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public void sendToTokens(List<String> tokens, PushMessage message) {
        if (tokens == null || tokens.isEmpty() || message == null) {
            return;
        }
        String accessToken;
        try {
            accessToken = getAccessToken();
        } catch (Exception e) {
            monitoringMetrics.notificationFailure("push");
            log.warn("Failed to obtain FCM access token: {}", e.getMessage());
            return;
        }

        for (String token : tokens) {
            if (token == null || token.isBlank()) {
                continue;
            }
            try {
                sendOne(accessToken, token, message);
            } catch (Exception e) {
                // Do not break notification creation for bad tokens / transient push failures.
                log.warn("Failed to send FCM push: {}", e.getMessage());
            }
        }
    }

    private void sendOne(String accessToken, String token, PushMessage message) {
        Map<String, Object> payload = Map.of(
                "message", Map.of(
                        "token", token,
                        "notification", Map.of(
                                "title", message.title(),
                                "body", message.body()),
                        "data", message.data() == null ? Map.of() : message.data(),
                        "android", Map.of(
                                "priority", "HIGH",
                                "notification", Map.of(
                                        "channel_id", "hamrospace_notifications",
                                        "sound", "default")),
                        "apns", Map.of(
                                "payload", Map.of(
                                        "aps", Map.of("sound", "default")))));

        restClient.post()
                .uri("https://fcm.googleapis.com/v1/projects/{projectId}/messages:send", projectId)
                .header("Authorization", "Bearer " + accessToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(payload)
                .retrieve()
                .toBodilessEntity();
    }

    private synchronized String getAccessToken() throws Exception {
        Instant now = Instant.now();
        if (cachedAccessToken != null && now.isBefore(tokenExpiry.minusSeconds(60))) {
            return cachedAccessToken;
        }

        Instant expiry = now.plusSeconds(3600);
        String assertion = Jwts.builder()
                .issuer(clientEmail)
                .subject(clientEmail)
                .claim("aud", tokenUri)
                .claim("scope", FCM_SCOPE)
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiry))
                .signWith(privateKey, Jwts.SIG.RS256)
                .compact();

        String body = "grant_type=urn%3Aietf%3Aparams%3Aoauth%3Agrant-type%3Ajwt-bearer&assertion=" + assertion;
        String response = restClient.post()
                .uri(tokenUri)
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .body(body)
                .retrieve()
                .body(String.class);

        JsonNode json = objectMapper.readTree(response);
        String accessToken = json.path("access_token").asText(null);
        int expiresIn = json.path("expires_in").asInt(3600);
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalStateException("FCM token exchange returned no access_token");
        }
        this.cachedAccessToken = accessToken;
        this.tokenExpiry = now.plusSeconds(expiresIn);
        return accessToken;
    }

    private static String required(JsonNode root, String field) {
        String value = root.path(field).asText(null);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Missing required service account field: " + field);
        }
        return value;
    }

    private static PrivateKey parsePrivateKey(String pem) throws Exception {
        String normalized = pem
                .replace("-----BEGIN PRIVATE KEY-----", "")
                .replace("-----END PRIVATE KEY-----", "")
                .replaceAll("\\s", "");
        byte[] der = Base64.getDecoder().decode(normalized);
        return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(der));
    }
}
