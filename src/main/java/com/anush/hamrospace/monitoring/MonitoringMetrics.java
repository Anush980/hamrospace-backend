package com.anush.hamrospace.monitoring;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.anush.hamrospace.booking.enums.BookingStatus;
import com.anush.hamrospace.booking.repository.BookingRepository;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;

/**
 * Application business metrics. Every recording path is defensive: a metrics
 * failure must never fail or roll back a user request.
 */
@Component
@Slf4j
public class MonitoringMetrics {

    private static final String PAYMENTS = "hamrospace.payments";
    private static final String LOGIN_FAILURES = "hamrospace.login.failures";
    private static final String NOTIFICATION_FAILURES = "hamrospace.notification.failures";

    private final MeterRegistry registry;
    private final JdbcTemplate jdbcTemplate;
    private final BookingRepository bookingRepository;
    private final Map<BookingStatus, Long> bookingsByStatus = new ConcurrentHashMap<>();
    private final AtomicInteger databaseUp = new AtomicInteger(0);
    private final AtomicReference<Double> databasePingSeconds = new AtomicReference<>(0.0);

    public MonitoringMetrics(MeterRegistry registry, JdbcTemplate jdbcTemplate,
            BookingRepository bookingRepository) {
        this.registry = registry;
        this.jdbcTemplate = jdbcTemplate;
        this.bookingRepository = bookingRepository;
        registerMetrics();
        initializeKnownSeries();
    }

    private void registerMetrics() {
        try {
            Gauge.builder("hamrospace.database.up", databaseUp, AtomicInteger::get)
                    .description("1 when the application can query PostgreSQL")
                    .register(registry);
            Gauge.builder("hamrospace.database.ping.seconds", databasePingSeconds, AtomicReference::get)
                    .description("Last PostgreSQL SELECT 1 latency in seconds")
                    .register(registry);
            for (BookingStatus status : BookingStatus.values()) {
                bookingsByStatus.put(status, 0L);
                Gauge.builder("hamrospace.bookings", bookingsByStatus,
                        map -> map.getOrDefault(status, 0L))
                        .description("Current bookings grouped by status")
                        .tag("status", status.name())
                        .register(registry);
            }
        } catch (Throwable t) {
            log.debug("Failed to register monitoring gauges", t);
        }
    }

    private void initializeKnownSeries() {
        safe(() -> {
            for (String result : new String[] { "success", "failure" }) {
                Counter.builder(PAYMENTS).tag("result", result).register(registry);
            }
            for (String channel : new String[] { "email", "push" }) {
                Counter.builder(NOTIFICATION_FAILURES).tag("channel", channel).register(registry);
            }
            for (String reason : new String[] { "invalid_credentials", "suspended", "blocked" }) {
                Counter.builder(LOGIN_FAILURES).tag("reason", reason).register(registry);
            }
            Counter.builder("hamrospace.registrations").register(registry);
            for (String purpose : new String[] { "FOR_RENT", "FOR_SALE" }) {
                Counter.builder("hamrospace.listings.created.total").tag("purpose", purpose).register(registry);
            }
        });
    }

    public void registrationAfterCommit() {
        runAfterCommit(() -> increment("hamrospace.registrations"));
    }

    public void listingCreatedAfterCommit(String purpose) {
        String label = purpose == null || purpose.isBlank() ? "UNKNOWN" : purpose;
        runAfterCommit(() -> Counter.builder("hamrospace.listings.created.total")
                .tag("purpose", label).register(registry).increment());
    }

    public void paymentResultAfterCommit(boolean success) {
        runAfterCommit(() -> Counter.builder(PAYMENTS)
                .tag("result", success ? "success" : "failure")
                .register(registry).increment());
    }

    public void loginFailure(String reason) {
        safe(() -> Counter.builder(LOGIN_FAILURES)
                .tag("reason", reason == null ? "unknown" : reason)
                .register(registry).increment());
    }

    public void notificationFailure(String channel) {
        safe(() -> Counter.builder(NOTIFICATION_FAILURES)
                .tag("channel", channel == null ? "unknown" : channel)
                .register(registry).increment());
    }

    @Scheduled(fixedDelayString = "${app.monitoring.refresh-interval-ms:30000}",
            initialDelayString = "${app.monitoring.refresh-initial-delay-ms:1000}")
    public void refreshGauges() {
        try {
            long start = System.nanoTime();
            Integer one = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            double elapsedSeconds = (System.nanoTime() - start) / 1_000_000_000.0;
            databasePingSeconds.set(elapsedSeconds);
            databaseUp.set(one != null && one == 1 ? 1 : 0);
        } catch (Throwable t) {
            databaseUp.set(0);
            log.warn("PostgreSQL health metric check failed: {}", t.getMessage());
        }
        try {
            for (BookingStatus status : BookingStatus.values()) {
                long count = bookingRepository.countByStatusAndDeletedAtIsNull(status);
                bookingsByStatus.put(status, count);
            }
        } catch (Throwable t) {
            log.warn("Booking status metric refresh failed: {}", t.getMessage());
        }
    }

    private void increment(String name) {
        safe(() -> registry.counter(name).increment());
    }

    private void runAfterCommit(Runnable action) {
        try {
            Runnable safeAction = () -> safe(action);
            if (TransactionSynchronizationManager.isSynchronizationActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        safeAction.run();
                    }
                });
            } else {
                safeAction.run();
            }
        } catch (Throwable t) {
            log.debug("Failed to schedule monitoring metric update", t);
        }
    }

    private void safe(Runnable action) {
        try {
            action.run();
        } catch (Throwable t) {
            log.debug("Monitoring metric update failed", t);
        }
    }
}
