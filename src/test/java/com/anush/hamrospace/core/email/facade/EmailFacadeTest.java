package com.anush.hamrospace.core.email.facade;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.anush.hamrospace.core.config.AppProperties;
import com.anush.hamrospace.core.email.dto.request.SendEmailRequest;
import com.anush.hamrospace.core.email.service.EmailService;

class EmailFacadeTest {

    @Test
    void paymentReceivedEmailUsesTemplatePathWithoutDuplicateEmailPrefix() {
        AppProperties appProperties = mock(AppProperties.class);
        when(appProperties.getFrontendUrl()).thenReturn("http://localhost:3000");
        when(appProperties.getName()).thenReturn("HamroSpace");
        EmailService emailService = mock(EmailService.class);
        EmailFacade facade = new EmailFacade(appProperties, emailService);

        facade.sendPaymentReceivedEmail(
                "guest@example.com", "Guest User", "Sunny flat", Instant.now(),
                new BigDecimal("50.00"), "NPR", "KHALTI", "ref-1", UUID.randomUUID());

        ArgumentCaptor<SendEmailRequest> captor = ArgumentCaptor.forClass(SendEmailRequest.class);
        verify(emailService).sendEmail(captor.capture());
        assertThat(captor.getValue().templateName()).isEqualTo("payment/payment-received.html");
    }
}
