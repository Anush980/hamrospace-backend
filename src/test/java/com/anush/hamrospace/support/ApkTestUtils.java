package com.anush.hamrospace.support;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;

import com.android.apksig.ApkSigner;

public final class ApkTestUtils {
    private ApkTestUtils() {}

    public static Path writeResource(String name, Path dir) throws Exception {
        Path out = dir.resolve(name);
        try (InputStream in = ApkTestUtils.class.getResourceAsStream("/apk/" + name)) {
            if (in == null) throw new IllegalStateException("Missing test resource " + name);
            Files.copy(in, out, StandardCopyOption.REPLACE_EXISTING);
        }
        return out;
    }

    public static Path generateKeystore(Path path, String alias, String pass) throws Exception {
        Process p = new ProcessBuilder(
                "keytool", "-genkeypair", "-keystore", path.toString(), "-storetype", "PKCS12",
                "-storepass", pass, "-keypass", pass, "-alias", alias,
                "-keyalg", "RSA", "-keysize", "2048", "-validity", "3650",
                "-dname", "CN=HamroSpace Test", "-noprompt")
                .redirectErrorStream(true).start();
        String output = new String(p.getInputStream().readAllBytes());
        if (p.waitFor() != 0) throw new IllegalStateException("keytool failed: " + output);
        return path;
    }

    public static String certFingerprint(Path keystore, String alias, String pass) throws Exception {
        return fingerprint(loadCert(keystore, alias, pass));
    }

    public static String fingerprint(X509Certificate cert) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(cert.getEncoded())).toUpperCase(Locale.ROOT);
    }

    private static X509Certificate loadCert(Path keystore, String alias, String pass) throws Exception {
        return (X509Certificate) loadStore(keystore, pass).getCertificate(alias);
    }

    private static KeyStore loadStore(Path keystore, String pass) throws Exception {
        KeyStore ks = KeyStore.getInstance("PKCS12");
        try (InputStream in = Files.newInputStream(keystore)) {
            ks.load(in, pass.toCharArray());
        }
        return ks;
    }

    public static Path sign(Path unsignedApk, Path keystore, String alias, String pass, Path output) throws Exception {
        KeyStore ks = loadStore(keystore, pass);
        PrivateKey key = (PrivateKey) ks.getKey(alias, pass.toCharArray());
        X509Certificate cert = (X509Certificate) ks.getCertificate(alias);
        ApkSigner.SignerConfig config = new ApkSigner.SignerConfig.Builder(alias, key, List.of(cert)).build();
        new ApkSigner.Builder(List.of(config))
                .setInputApk(unsignedApk.toFile())
                .setOutputApk(output.toFile())
                .setMinSdkVersion(24)
                .setV1SigningEnabled(true)
                .setV2SigningEnabled(true)
                .build()
                .sign();
        return output;
    }
}
