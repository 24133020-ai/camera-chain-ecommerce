package com.camerachain.service.impl;

import com.camerachain.entity.OtpToken;
import com.camerachain.entity.OtpType;
import com.camerachain.repository.OtpTokenRepository;
import com.camerachain.service.BusinessException;
import com.camerachain.service.auth.MailService;
import com.camerachain.service.auth.OtpService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.security.SecureRandom;
import java.time.LocalDateTime;

/** OTP 6 số, hết hạn sau 5 phút, gửi lại sau 60 giây, nhập sai tối đa 5 lần. */
@Service
@Transactional(noRollbackFor = BusinessException.class) // giữ lại số lần nhập sai khi báo lỗi
public class OtpServiceImpl implements OtpService {
    private static final int TTL_MINUTES = 5;
    private static final int RESEND_SECONDS = 60;
    private static final int MAX_ATTEMPTS = 5;
    private final SecureRandom random = new SecureRandom();
    private final OtpTokenRepository tokens;
    private final PasswordEncoder encoder;
    private final MailService mail;

    public OtpServiceImpl(OtpTokenRepository tokens, PasswordEncoder encoder, MailService mail) {
        this.tokens = tokens;
        this.encoder = encoder;
        this.mail = mail;
    }

    @Override
    public void send(String email, OtpType type) {
        tokens.findFirstByEmailAndTypeOrderByIdDesc(email, type).ifPresent(last -> {
            if (last.getCreatedAt().isAfter(LocalDateTime.now().minusSeconds(RESEND_SECONDS))) {
                throw new BusinessException("Vui lòng đợi 60 giây trước khi yêu cầu mã mới.");
            }
        });
        tokens.deleteAll(tokens.findByEmailAndType(email, type));
        String code = String.format("%06d", random.nextInt(1_000_000));
        OtpToken token = new OtpToken();
        token.setEmail(email);
        token.setType(type);
        token.setOtpCode(encoder.encode(code)); // không lưu OTP dạng rõ
        token.setExpiryTime(LocalDateTime.now().plusMinutes(TTL_MINUTES));
        tokens.save(token);
        try {
            mail.sendOtp(email, code, type == OtpType.REGISTER ? "kích hoạt tài khoản" : "đặt lại mật khẩu");
        } catch (BusinessException e) {
            tokens.delete(token);
            throw e;
        }
    }

    @Override
    public void verify(String email, OtpType type, String code) {
        OtpToken token = tokens.findFirstByEmailAndTypeOrderByIdDesc(email, type)
                .orElseThrow(() -> new BusinessException("Mã OTP không đúng hoặc đã hết hạn."));
        if (token.getExpiryTime().isBefore(LocalDateTime.now()) || token.getAttempts() >= MAX_ATTEMPTS) {
            throw new BusinessException("Mã OTP đã hết hiệu lực. Hãy yêu cầu mã mới.");
        }
        if (!encoder.matches(code, token.getOtpCode())) {
            token.setAttempts(token.getAttempts() + 1);
            throw new BusinessException("Mã OTP không đúng.");
        }
        tokens.delete(token);
    }
}
