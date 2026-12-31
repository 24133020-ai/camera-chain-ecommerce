package com.camerachain.dto;

import jakarta.validation.constraints.*;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.util.*;

public class ProfileForm {
    @NotBlank(message = "Vui lòng nhập họ tên")
    @Size(max = 150, message = "Tối đa 150 ký tự")
    private String fullName;

    @Pattern(regexp = "^$|^0\\d{9}$", message = "Số điện thoại gồm 10 số, bắt đầu bằng 0")
    private String phone;

    @Size(max = 500, message = "Tối đa 500 ký tự")
    private String bio;

    private MultipartFile avatar;

    private MultipartFile cover;

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public MultipartFile getAvatar() { return avatar; }
    public void setAvatar(MultipartFile avatar) { this.avatar = avatar; }
    public MultipartFile getCover() { return cover; }
    public void setCover(MultipartFile cover) { this.cover = cover; }
}
