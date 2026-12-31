package com.camerachain.service.impl;

import com.camerachain.dto.*;
import com.camerachain.entity.*;
import com.camerachain.repository.RoleRepository;
import com.camerachain.repository.UserRepository;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.auth.*;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.Locale;

@Service
@Transactional(noRollbackFor = BusinessException.class)
public class AuthServiceImpl implements AuthService {
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final OtpService otp;

    public AuthServiceImpl(UserRepository users, RoleRepository roles, PasswordEncoder encoder, OtpService otp) {
        this.users = users;
        this.roles = roles;
        this.encoder = encoder;
        this.otp = otp;
    }

    private static String normalize(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    public void register(RegisterForm form) {
        String email = normalize(form.getEmail());
        User user = users.findByEmailIgnoreCase(email).orElse(null);
        if (user != null && user.isEnabled()) {
            throw new BusinessException("Email này đã được đăng ký.");
        }
        if (user == null) {
            user = new User();
            user.setEmail(email);
            user.setRole(roles.findByName(RoleName.USER)
                    .orElseThrow(() -> new IllegalStateException("Thiếu role USER")));
        }
        // Gửi OTP trước: nếu bị chặn (60 giây) hoặc lỗi mail thì không đổi mật khẩu đang chờ kích hoạt
        otp.send(email, OtpType.REGISTER);
        user.setFullName(form.getFullName().trim());
        user.setPassword(encoder.encode(form.getPassword()));
        users.save(user);
    }

    @Override
    public void verifyRegistration(String email, String code) {
        String mail = normalize(email);
        otp.verify(mail, OtpType.REGISTER, code);
        User user = users.findByEmailIgnoreCase(mail)
                .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại."));
        user.setEnabled(true);
    }

    @Override
    public void resendRegistrationOtp(String email) {
        String mail = normalize(email);
        users.findByEmailIgnoreCase(mail).filter(u -> !u.isEnabled())
                .ifPresent(u -> otp.send(mail, OtpType.REGISTER));
    }

    @Override
    public AppUserDetails authenticate(String email, String password) {
        User user = users.findByEmailIgnoreCase(normalize(email)).orElse(null);
        if (user == null || !encoder.matches(password, user.getPassword())) {
            throw new BusinessException("Email hoặc mật khẩu không đúng.");
        }
        if (user.isLocked()) throw new BusinessException("Tài khoản đã bị khóa.");
        if (!user.isEnabled()) throw new AccountNotVerifiedException();
        return new AppUserDetails(user);
    }

    @Override
    public void requestPasswordReset(String email) {
        String mail = normalize(email);
        users.findByEmailIgnoreCase(mail).filter(User::isEnabled).ifPresent(u -> {
            try {
                otp.send(mail, OtpType.RESET_PASSWORD);
            } catch (BusinessException ignored) {
                // không tiết lộ email có tồn tại hay không
            }
        });
    }

    @Override
    public void resetPassword(ResetForm form) {
        String mail = normalize(form.getEmail());
        otp.verify(mail, OtpType.RESET_PASSWORD, form.getOtp());
        User user = users.findByEmailIgnoreCase(mail)
                .orElseThrow(() -> new BusinessException("Tài khoản không tồn tại."));
        user.setPassword(encoder.encode(form.getPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1); // đăng xuất mọi thiết bị
    }

    @Override
    public AppUserDetails changePassword(Long userId, ChangePasswordForm form) {
        User user = users.findById(userId).orElseThrow();
        if (!encoder.matches(form.getCurrentPassword(), user.getPassword())) {
            throw new BusinessException("Mật khẩu hiện tại không đúng.");
        }
        user.setPassword(encoder.encode(form.getPassword()));
        user.setTokenVersion(user.getTokenVersion() + 1);
        return new AppUserDetails(user);
    }
}
