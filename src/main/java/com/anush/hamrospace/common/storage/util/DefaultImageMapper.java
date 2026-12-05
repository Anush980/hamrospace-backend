package com.anush.hamrospace.common.storage.util;

import org.mapstruct.Named;
import org.springframework.stereotype.Component;

import com.anush.hamrospace.common.storage.service.StorageService;
import com.anush.hamrospace.core.config.storage.StorageProperties;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class DefaultImageMapper {

public static final String ALWAYS_RESOLVE_IMAGE = "java(true)";
private final StorageProperties storageProperties;

    private String avatar = "defaults/avatar.png";
    private String listing= "defaults/listing.png";
    
    public final StorageService storageService;

    @Named("toAvatarImageUrl")
    public String toAvatarImageUrl(String relativePath) {
        return storageService.getFullUrl(relativePath, avatar);
    }

    @Named("toListingImageUrl")
    public String toListingImageUrl(String relativePath){
        return storageService.getFullUrl(relativePath, listing);
    }

    @Named("toPublicUrl")
public String toPublicUrl(String objectKey) {
    String publicBaseUrl = storageProperties.getS3() != null
            ? storageProperties.getS3().getPublicDomain()
            : null;

    if (objectKey == null || objectKey.isBlank() || publicBaseUrl == null || publicBaseUrl.isBlank()) {
        return null;
    }

    String base = publicBaseUrl.endsWith("/")
            ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1)
            : publicBaseUrl;
    String key = objectKey.startsWith("/") ? objectKey.substring(1) : objectKey;
    return base + "/" + key;
}
}
