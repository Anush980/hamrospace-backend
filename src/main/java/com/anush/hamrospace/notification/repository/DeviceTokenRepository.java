package com.anush.hamrospace.notification.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.anush.hamrospace.common.repository.AbstractRepository;
import com.anush.hamrospace.notification.entity.DeviceToken;

public interface DeviceTokenRepository extends AbstractRepository<DeviceToken> {

    Optional<DeviceToken> findByTokenAndDeletedAtIsNull(String token);

    List<DeviceToken> findByUserIdAndActiveTrueAndDeletedAtIsNull(UUID userId);

    List<DeviceToken> findByUserIdInAndActiveTrueAndDeletedAtIsNull(List<UUID> userIds);

    List<DeviceToken> findByUserIsNullAndActiveTrueAndDeletedAtIsNull();
}
