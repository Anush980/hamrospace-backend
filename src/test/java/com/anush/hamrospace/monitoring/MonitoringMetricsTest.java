package com.anush.hamrospace.monitoring;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.anush.hamrospace.booking.repository.BookingRepository;

import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

class MonitoringMetricsTest {

    @Test
    void businessCountersOnlyIncrementAfterTransactionCommit() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        MonitoringMetrics metrics = new MonitoringMetrics(registry, mock(JdbcTemplate.class),
                mock(BookingRepository.class));

        TransactionSynchronizationManager.initSynchronization();
        try {
            metrics.registrationAfterCommit();
            metrics.listingCreatedAfterCommit("FOR_RENT");
            metrics.paymentResultAfterCommit(true);
            assertThat(registry.get("hamrospace.registrations").counter().count()).isZero();
            assertThat(registry.get("hamrospace.listings.created.total").tag("purpose", "FOR_RENT").counter().count()).isZero();
            assertThat(registry.get("hamrospace.payments").tag("result", "success").counter().count()).isZero();

            List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
            synchronizations.forEach(TransactionSynchronization::afterCommit);

            assertThat(registry.get("hamrospace.registrations").counter().count()).isEqualTo(1);
            assertThat(registry.get("hamrospace.listings.created.total").tag("purpose", "FOR_RENT").counter().count()).isEqualTo(1);
            assertThat(registry.get("hamrospace.payments").tag("result", "success").counter().count()).isEqualTo(1);
        } finally {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void metricsNeverBreakCallerWhenMeterRegistryFails() {
        MeterRegistry failing = mock(MeterRegistry.class);
        when(failing.counter(any(String.class))).thenThrow(new IllegalStateException("registry down"));
        MonitoringMetrics metrics = new MonitoringMetrics(failing, mock(JdbcTemplate.class),
                mock(BookingRepository.class));

        assertThatCode(() -> {
            metrics.loginFailure("invalid_credentials");
            metrics.notificationFailure("email");
            metrics.registrationAfterCommit();
        }).doesNotThrowAnyException();
    }

    @Test
    void gaugesRefreshFromDatabaseAndBookingRepository() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        BookingRepository bookings = mock(BookingRepository.class);
        when(jdbc.queryForObject("SELECT 1", Integer.class)).thenReturn(1);
        when(bookings.countByStatusAndDeletedAtIsNull(any())).thenReturn(4L);
        MonitoringMetrics metrics = new MonitoringMetrics(registry, jdbc, bookings);

        metrics.refreshGauges();

        assertThat(registry.get("hamrospace.database.up").gauge().value()).isEqualTo(1.0);
        assertThat(registry.get("hamrospace.bookings").tags("status", "CONFIRMED").gauge().value()).isEqualTo(4.0);
    }

    @Test
    void knownFailureSeriesExistAtStartup() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();
        new MonitoringMetrics(registry, mock(JdbcTemplate.class), mock(BookingRepository.class));
        assertThat(registry.find("hamrospace.payments").tag("result", "success").counter()).isNotNull();
        assertThat(registry.find("hamrospace.payments").tag("result", "failure").counter()).isNotNull();
        assertThat(registry.find("hamrospace.notification.failures").tag("channel", "email").counter()).isNotNull();
        assertThat(registry.find("hamrospace.notification.failures").tag("channel", "push").counter()).isNotNull();
        assertThat(registry.find("hamrospace.notification.failures").tag("channel", "sms").counter()).isNull();
    }
}
