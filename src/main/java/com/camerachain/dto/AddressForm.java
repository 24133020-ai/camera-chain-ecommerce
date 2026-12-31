package com.camerachain.dto;

import jakarta.validation.constraints.*;
import org.springframework.web.multipart.MultipartFile;
import java.math.BigDecimal;
import java.util.*;

public class AddressForm {
    private Long id;

    @NotBlank(message = "Vui lòng nhập người nhận")
    @Size(max = 150, message = "Tối đa 150 ký tự")
    private String recipientName;

    @NotBlank(message = "Vui lòng nhập số điện thoại")
    @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại gồm 10 số, bắt đầu bằng 0")
    private String phone;

    @NotBlank(message = "Vui lòng nhập tỉnh/thành")
    @Size(max = 100, message = "Tối đa 100 ký tự")
    private String province;

    @NotBlank(message = "Vui lòng nhập quận/huyện")
    @Size(max = 100, message = "Tối đa 100 ký tự")
    private String district;

    @NotBlank(message = "Vui lòng nhập phường/xã")
    @Size(max = 100, message = "Tối đa 100 ký tự")
    private String ward;

    @NotBlank(message = "Vui lòng nhập địa chỉ chi tiết")
    @Size(max = 300, message = "Tối đa 300 ký tự")
    private String detail;

    private boolean defaultAddress;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getRecipientName() { return recipientName; }
    public void setRecipientName(String recipientName) { this.recipientName = recipientName; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getProvince() { return province; }
    public void setProvince(String province) { this.province = province; }
    public String getDistrict() { return district; }
    public void setDistrict(String district) { this.district = district; }
    public String getWard() { return ward; }
    public void setWard(String ward) { this.ward = ward; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public boolean isDefaultAddress() { return defaultAddress; }
    public void setDefaultAddress(boolean defaultAddress) { this.defaultAddress = defaultAddress; }
}
