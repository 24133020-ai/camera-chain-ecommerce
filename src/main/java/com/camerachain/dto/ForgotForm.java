package com.camerachain.dto;

import jakarta.validation.constraints.*;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.util.*;

public class ForgotForm {
    @NotBlank(message = "Vui lòng nhập email")
    @Email(message = "Email không hợp lệ")
    @Size(max = 150)
    private String email;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
}
