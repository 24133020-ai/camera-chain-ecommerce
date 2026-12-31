package com.camerachain.service.auth;

import com.camerachain.dto.*;
import com.camerachain.security.AppUserDetails;

public interface AuthService {
    void register(RegisterForm form);
    void verifyRegistration(String email, String otp);
    void resendRegistrationOtp(String email);
    AppUserDetails authenticate(String email, String password);
    void requestPasswordReset(String email);
    void resetPassword(ResetForm form);
    AppUserDetails changePassword(Long userId, ChangePasswordForm form);
}
