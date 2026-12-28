package com.anush.hamrospace.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;

import com.anush.hamrospace.common.storage.service.StorageService;

import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Shared stubbed infrastructure beans so @SpringBootTest integration tests can
 * boot the full application context against the real test database without
 * external S3/email dependencies.
 */
@TestConfiguration
public class IntegrationTestBeans {

    @Bean
    public StorageService storageService() {
        return org.mockito.Mockito.mock(StorageService.class);
    }

    @Bean
    public S3Client s3Client() {
        return org.mockito.Mockito.mock(S3Client.class);
    }

    @Bean
    public S3Presigner s3Presigner() {
        return org.mockito.Mockito.mock(S3Presigner.class);
    }

    @Bean
    public com.resend.Resend resend() {
        return org.mockito.Mockito.mock(com.resend.Resend.class);
    }
}
