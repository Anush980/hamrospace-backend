package com.anush.hamrospace.core.config.jackson;

import java.io.IOException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;

/**
 * Accepts the date-time strings clients commonly send for {@link Instant} fields:
 *
 * <ul>
 *   <li>{@code 2026-12-03T00:00:00Z} (UTC)</li>
 *   <li>{@code 2026-12-03T00:00:00+05:45} (offset)</li>
 *   <li>{@code 2026-12-03T00:00:00} (no zone; treated as UTC, matching the app's date picker)</li>
 *   <li>{@code 2026-12-03} / {@code 2026-12-03 00:00:00} (date only / space separator)</li>
 *   <li>epoch milliseconds</li>
 * </ul>
 *
 * Jackson's default {@code InstantDeserializer} rejects the zone-less forms, which is what
 * the Flutter client used to send before this fix.
 */
public class LenientInstantDeserializer extends JsonDeserializer<Instant> {

    @Override
    public Instant deserialize(JsonParser parser, DeserializationContext context) throws IOException {
        if (parser.currentToken() != null && parser.currentToken().isNumeric()) {
            return Instant.ofEpochMilli(parser.getLongValue());
        }

        String raw = parser.getText();
        if (raw == null || raw.isBlank()) {
            return null;
        }

        String value = raw.trim().replace(' ', 'T');
        Instant instant = parse(value);
        if (instant != null) {
            return instant;
        }

        throw context.weirdStringException(raw, Instant.class,
                "Expected an ISO-8601 date-time (for example 2026-12-03T00:00:00Z)");
    }

    private Instant parse(String value) {
        try {
            return Instant.parse(value);
        } catch (DateTimeParseException ignored) {
            // Try the next shape.
        }
        try {
            return OffsetDateTime.parse(value).toInstant();
        } catch (DateTimeParseException ignored) {
            // Try the next shape.
        }
        try {
            return LocalDateTime.parse(value).toInstant(ZoneOffset.UTC);
        } catch (DateTimeParseException ignored) {
            // Try the next shape.
        }
        try {
            return LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant();
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
