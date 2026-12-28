package com.anush.hamrospace.release.service;

import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

import org.springframework.stereotype.Service;

import com.android.apksig.ApkVerifier;
import com.anush.hamrospace.core.config.release.AppReleaseProperties;
import com.anush.hamrospace.core.exception.http.BadRequestException;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.dongliu.apk.parser.ApkFile;
import net.dongliu.apk.parser.bean.ApkMeta;

@Service
@RequiredArgsConstructor
@Slf4j
public class ApkVerificationService {

    private static final Pattern DEBUGGABLE = Pattern.compile("android:debuggable\\s*=\\s*\"true\"", Pattern.CASE_INSENSITIVE);

    private final AppReleaseProperties properties;

    public VerifiedApk verify(Path apkPath) {
        try (ApkFile apkFile = new ApkFile(apkPath.toFile())) {
            ApkMeta meta = apkFile.getApkMeta();
            if (meta == null) {
                throw new BadRequestException("File is not a valid APK");
            }
            if (meta.getSplit() != null && !meta.getSplit().isBlank()) {
                throw new BadRequestException("Split APKs are not accepted. Upload one universal APK.");
            }
            if (meta.getPackageName() == null || !meta.getPackageName().equals(properties.getPackageName())) {
                throw new BadRequestException("APK package name does not match " + properties.getPackageName());
            }
            if (meta.getVersionCode() == null || meta.getVersionCode() <= 0) {
                throw new BadRequestException("APK version code is missing or invalid");
            }
            if (meta.getVersionName() == null || meta.getVersionName().isBlank()) {
                throw new BadRequestException("APK version name is missing");
            }
            String manifest = apkFile.getManifestXml();
            if (manifest != null && DEBUGGABLE.matcher(manifest).find()) {
                throw new BadRequestException("Debug builds are not accepted. Upload a signed release APK.");
            }

            ApkVerifier.Result result = new ApkVerifier.Builder(apkPath.toFile())
                    .setMinCheckedPlatformVersion(24)
                    .build()
                    .verify();
            if (!result.isVerified()) {
                throw new BadRequestException("APK signature verification failed");
            }
            List<X509Certificate> signers = result.getSignerCertificates();
            if (signers == null || signers.isEmpty()) {
                throw new BadRequestException("APK is not signed");
            }
            String expected = normalizeFingerprint(properties.getCertSha256());
            if (expected.isBlank()) {
                throw new IllegalStateException("ANDROID_RELEASE_CERT_SHA256 is not configured");
            }
            String actual = null;
            for (X509Certificate cert : signers) {
                String candidate = fingerprint(cert);
                if (actual == null) {
                    actual = candidate;
                }
                if (candidate.equals(expected)) {
                    actual = candidate;
                    break;
                }
            }
            if (actual == null || !actual.equals(expected)) {
                throw new BadRequestException("APK is not signed with the configured release certificate");
            }
            return new VerifiedApk(
                    meta.getPackageName(),
                    meta.getVersionName().trim(),
                    meta.getVersionCode(),
                    actual);
        } catch (BadRequestException e) {
            throw e;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            log.debug("APK verification failed", e);
            log.warn("APK verification failed: {}", e.toString());
            throw new BadRequestException("File is not a valid signed APK");
        }
    }

    private static String fingerprint(X509Certificate cert) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(cert.getEncoded())).toUpperCase(Locale.ROOT);
        } catch (Exception e) {
            throw new IllegalStateException("Could not compute certificate fingerprint", e);
        }
    }

    public static String normalizeFingerprint(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[^0-9a-fA-F]", "").toUpperCase(Locale.ROOT);
    }

    public record VerifiedApk(String packageName, String versionName, long versionCode, String certificateSha256) {
    }
}
