package com.anush.hamrospace.release;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.anush.hamrospace.core.exception.http.BadRequestException;
import com.anush.hamrospace.release.dto.request.AppReleaseFinalizeRequest;
import com.anush.hamrospace.release.dto.request.AppReleasePresignRequest;
import com.anush.hamrospace.release.dto.response.AdminAppReleaseResponse;
import com.anush.hamrospace.release.dto.response.AppReleasePresignResponse;
import com.anush.hamrospace.release.dto.response.PublicAppReleaseStatusResponse;
import com.anush.hamrospace.release.enums.ReleaseStatus;
import com.anush.hamrospace.release.repository.AppReleaseRepository;
import com.anush.hamrospace.release.service.AppReleaseService;
import com.anush.hamrospace.release.service.AppReleaseStorageService;
import com.anush.hamrospace.support.ApkTestUtils;
import com.anush.hamrospace.support.FakeS3Server;

@SpringBootTest
@ActiveProfiles("it")
@Import(AppReleaseIntegrationTest.TestBeans.class)
class AppReleaseIntegrationTest {

    private static final String BUCKET = "test-bucket";
    private static final long MAX_SIZE = 20_000;
    private static FakeS3Server s3;
    private static String certSha;
    private static Path validApk;
    private static Path newerApk;
    private static Path wrongPkgApk;
    private static Path debuggableApk;
    private static Path wrongCertApk;
    private static Path fakeApk;

    @BeforeAll
    static void setUpFixtures() throws Exception {
        Path dir = Files.createTempDirectory("apk-fixtures-");
        Path releaseKey = ApkTestUtils.generateKeystore(dir.resolve("release.p12"), "release", "testpass");
        Path otherKey = ApkTestUtils.generateKeystore(dir.resolve("other.p12"), "other", "testpass");
        certSha = ApkTestUtils.certFingerprint(releaseKey, "release", "testpass");
        validApk = ApkTestUtils.sign(ApkTestUtils.writeResource("valid-unsigned.apk", dir), releaseKey, "release", "testpass", dir.resolve("valid.apk"));
        newerApk = ApkTestUtils.sign(ApkTestUtils.writeResource("newer-unsigned.apk", dir), releaseKey, "release", "testpass", dir.resolve("newer.apk"));
        wrongPkgApk = ApkTestUtils.sign(ApkTestUtils.writeResource("wrongpkg-unsigned.apk", dir), releaseKey, "release", "testpass", dir.resolve("wrongpkg.apk"));
        debuggableApk = ApkTestUtils.sign(ApkTestUtils.writeResource("debuggable-unsigned.apk", dir), releaseKey, "release", "testpass", dir.resolve("debuggable.apk"));
        wrongCertApk = ApkTestUtils.sign(ApkTestUtils.writeResource("valid-unsigned.apk", dir), otherKey, "other", "testpass", dir.resolve("wrongcert.apk"));
        fakeApk = dir.resolve("fake.apk");
        Files.writeString(fakeApk, "this is not an apk file");
        s3 = new FakeS3Server(BUCKET);
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("app.storage.provider", () -> "s3");
        registry.add("app.storage.presign-expiration-duration", () -> "300");
        registry.add("app.storage.s3.region", () -> "us-east-1");
        registry.add("app.storage.s3.endpoint", () -> s3.endpoint());
        registry.add("app.storage.s3.access-key", () -> "test-access");
        registry.add("app.storage.s3.secret-key", () -> "test-secret");
        registry.add("app.storage.s3.bucket-name", () -> BUCKET);
        registry.add("app.storage.s3.public-domain", () -> s3.publicDomain());
        registry.add("app.android-release.package-name", () -> "com.anush.hamrospace");
        registry.add("app.android-release.cert-sha256", () -> certSha);
        registry.add("app.android-release.max-size-bytes", () -> String.valueOf(MAX_SIZE));
    }

    @TestConfiguration
    static class TestBeans {
        @Bean
        com.resend.Resend resend() {
            return org.mockito.Mockito.mock(com.resend.Resend.class);
        }
    }

    @Autowired
    private AppReleaseService service;
    @Autowired
    private AppReleaseRepository repository;
    @Autowired
    private WebApplicationContext context;

    @BeforeEach
    void clean() {
        repository.deleteAll();
    }

    @Test
    void nonAdminGetsForbidden() throws Exception {
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/v1/admin/app-releases").with(user("regular").roles("USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void fullUploadPublishDownloadRollbackFlow() throws Exception {
        AppReleasePresignResponse presign = upload(validApk);
        AdminAppReleaseResponse draft = service.finalizeDraft(new AppReleaseFinalizeRequest(presign.objectKey(), "First release"));
        assertThat(draft.status()).isEqualTo(ReleaseStatus.DRAFT);
        assertThat(draft.versionName()).isEqualTo("1.0.0");
        assertThat(draft.versionCode()).isEqualTo(1L);
        // The stored key must be final, not the temporary presigned-upload key.
        var entity = repository.findById(draft.id()).orElseThrow();
        assertThat(entity.getObjectKey()).startsWith("app-releases/final/");
        assertThat(entity.getObjectKey()).doesNotStartWith("app-releases/tmp/");
        byte[] finalBytes = s3.get(entity.getObjectKey());
        assertThat(sha256(finalBytes)).isEqualTo(draft.sha256());

        // The old presigned URL can only write to the temp key, never over the verified final copy.
        putToPresignedUrl(presign.uploadUrl(), fakeApk);
        assertThat(sha256(s3.get(entity.getObjectKey()))).isEqualTo(draft.sha256());

        service.publish(draft.id());
        PublicAppReleaseStatusResponse current = service.current();
        assertThat(current.everPublished()).isTrue();
        assertThat(current.release()).isNotNull();
        assertThat(current.release().versionCode()).isEqualTo(1L);
        assertThat(current.release().sha256()).isEqualTo(draft.sha256());

        // Download via the public URL and compare the checksum.
        HttpResponse<byte[]> download = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(current.release().downloadUrl())).GET().build(),
                HttpResponse.BodyHandlers.ofByteArray());
        assertThat(download.statusCode()).isEqualTo(200);
        assertThat(sha256(download.body())).isEqualTo(draft.sha256());

        AppReleasePresignResponse presign2 = upload(newerApk);
        AdminAppReleaseResponse draft2 = service.finalizeDraft(new AppReleaseFinalizeRequest(presign2.objectKey(), "Second release"));
        service.publish(draft2.id());
        assertThat(service.current().release().versionCode()).isEqualTo(2L);
        assertThat(repository.findById(draft.id()).orElseThrow().getStatus()).isEqualTo(ReleaseStatus.ARCHIVED);

        // Rollback offers the old file again and keeps both stored files.
        service.rollback(draft.id());
        assertThat(service.current().release().versionCode()).isEqualTo(1L);
        assertThat(repository.findById(draft2.id()).orElseThrow().getStatus()).isEqualTo(ReleaseStatus.ARCHIVED);
        assertThat(s3.get(repository.findById(draft.id()).orElseThrow().getObjectKey())).isNotNull();
        assertThat(s3.get(repository.findById(draft2.id()).orElseThrow().getObjectKey())).isNotNull();

        // Public endpoint exposes only the current release.
        MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mvc.perform(get("/v1/app-releases/current"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.release.versionCode").value(1))
                .andExpect(jsonPath("$.data.everPublished").value(true));
    }

    @Test
    void rejectsInvalidApksAndOldVersions() throws Exception {
        // Fake APK
        AppReleasePresignResponse pFake = upload(fakeApk);
        assertThatThrownBy(() -> service.finalizeDraft(new AppReleaseFinalizeRequest(pFake.objectKey(), null)))
                .isInstanceOf(BadRequestException.class);

        // Wrong package
        AppReleasePresignResponse pWrongPkg = upload(wrongPkgApk);
        assertThatThrownBy(() -> service.finalizeDraft(new AppReleaseFinalizeRequest(pWrongPkg.objectKey(), null)))
                .isInstanceOf(BadRequestException.class);

        // Wrong certificate
        AppReleasePresignResponse pWrongCert = upload(wrongCertApk);
        assertThatThrownBy(() -> service.finalizeDraft(new AppReleaseFinalizeRequest(pWrongCert.objectKey(), null)))
                .isInstanceOf(BadRequestException.class);

        // Debuggable build
        AppReleasePresignResponse pDebug = upload(debuggableApk);
        assertThatThrownBy(() -> service.finalizeDraft(new AppReleaseFinalizeRequest(pDebug.objectKey(), null)))
                .isInstanceOf(BadRequestException.class);

        // Oversized file (declared small, actual upload large)
        AppReleasePresignResponse pLarge = service.presign(new AppReleasePresignRequest("big.apk", 10L));
        putBytes(pLarge.uploadUrl(), new byte[(int) MAX_SIZE + 100]);
        assertThatThrownBy(() -> service.finalizeDraft(new AppReleaseFinalizeRequest(pLarge.objectKey(), null)))
                .isInstanceOf(BadRequestException.class);
        assertThatThrownBy(() -> service.presign(new AppReleasePresignRequest("big.apk", MAX_SIZE + 1)))
                .isInstanceOf(BadRequestException.class);

        // Publish v2, then reject an older version code upload
        AppReleasePresignResponse pV2 = upload(newerApk);
        AdminAppReleaseResponse v2 = service.finalizeDraft(new AppReleaseFinalizeRequest(pV2.objectKey(), "v2"));
        service.publish(v2.id());

        AppReleasePresignResponse pOld = upload(validApk);
        assertThatThrownBy(() -> service.finalizeDraft(new AppReleaseFinalizeRequest(pOld.objectKey(), null)))
                .isInstanceOf(BadRequestException.class);
    }

    private AppReleasePresignResponse upload(Path apk) throws Exception {
        AppReleasePresignResponse presign = service.presign(new AppReleasePresignRequest("app.apk", Files.size(apk)));
        putToPresignedUrl(presign.uploadUrl(), apk);
        return presign;
    }

    private static void putToPresignedUrl(String url, Path file) throws Exception {
        HttpResponse<Void> res = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", AppReleaseStorageService.APK_CONTENT_TYPE)
                        .PUT(HttpRequest.BodyPublishers.ofFile(file))
                        .build(),
                HttpResponse.BodyHandlers.discarding());
        assertThat(res.statusCode()).isEqualTo(200);
    }

    private static void putBytes(String url, byte[] data) throws Exception {
        HttpResponse<Void> res = HttpClient.newHttpClient().send(
                HttpRequest.newBuilder(URI.create(url))
                        .header("Content-Type", AppReleaseStorageService.APK_CONTENT_TYPE)
                        .PUT(HttpRequest.BodyPublishers.ofByteArray(data))
                        .build(),
                HttpResponse.BodyHandlers.discarding());
        assertThat(res.statusCode()).isEqualTo(200);
    }

    private static String sha256(byte[] data) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(data));
    }
}
