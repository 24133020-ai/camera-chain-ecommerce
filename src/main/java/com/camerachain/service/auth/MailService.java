package com.camerachain.service.auth;

import com.camerachain.service.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class MailService {
    private static final Logger log = LoggerFactory.getLogger(MailService.class);
    private final ObjectProvider<JavaMailSender> sender;
    private final String username;

    public MailService(ObjectProvider<JavaMailSender> sender, @Value("${spring.mail.username:}") String username) {
        this.sender = sender;
        this.username = username;
    }

    public void sendOtp(String to, String otp, String purpose) {
        JavaMailSender mail = sender.getIfAvailable();
        if (mail == null || username.isBlank()) {
            // Chưa cấu hình Gmail: in OTP ra console để chạy thử ở máy cá nhân
            log.warn("===== [CHUA CAU HINH MAIL] OTP cua {} la: {} =====", to, otp);
            return;
        }
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(username);
        message.setTo(to);
        message.setSubject("[Camera Chain] Mã OTP " + purpose);
        message.setText("Mã OTP của bạn là: " + otp + "\nMã có hiệu lực trong 5 phút. Không chia sẻ mã này cho người khác.");
        try {
            mail.send(message);
        } catch (MailException e) {
            log.error("Gui mail that bai", e);
            throw new BusinessException("Không gửi được email. Vui lòng thử lại sau.");
        }
    }
}
