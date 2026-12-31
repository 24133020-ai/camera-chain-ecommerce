package com.camerachain.service;

/** Lỗi nghiệp vụ, thông báo được hiển thị trực tiếp cho người dùng. */
public class BusinessException extends RuntimeException {
    public BusinessException(String message) { super(message); }
}
