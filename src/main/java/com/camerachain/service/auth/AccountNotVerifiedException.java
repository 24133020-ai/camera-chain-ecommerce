package com.camerachain.service.auth;

import com.camerachain.service.BusinessException;

public class AccountNotVerifiedException extends BusinessException {
    public AccountNotVerifiedException() { super("Tài khoản chưa kích hoạt. Hãy nhập mã OTP (bấm Gửi lại nếu cần)."); }
}
