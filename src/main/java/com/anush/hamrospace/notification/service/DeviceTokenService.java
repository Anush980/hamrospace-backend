package com.anush.hamrospace.notification.service;

import com.anush.hamrospace.notification.dto.request.DeviceTokenRegisterRequest;

public interface DeviceTokenService {
    void register(DeviceTokenRegisterRequest request);
    void unregister(String token);
}
