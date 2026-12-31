package com.camerachain.service.auth;

import com.camerachain.entity.OtpType;

public interface OtpService {
    void send(String email, OtpType type);
    void verify(String email, OtpType type, String code);
}
