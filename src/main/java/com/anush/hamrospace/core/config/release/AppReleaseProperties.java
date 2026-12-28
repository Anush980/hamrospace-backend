package com.anush.hamrospace.core.config.release;

import org.springframework.boot.context.properties.ConfigurationProperties;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@ConfigurationProperties(prefix = "app.android-release")
public class AppReleaseProperties {
    private String packageName = "com.anush.hamrospace";
    private String certSha256 = "";
    private long maxSizeBytes = 150L * 1024 * 1024;
}
