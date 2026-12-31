package com.camerachain.controller;

import com.camerachain.service.BusinessException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.net.URI;
import java.util.Map;

/** Lỗi nghiệp vụ chưa được controller xử lý: quay lại trang trước kèm thông báo. */
@ControllerAdvice(annotations = Controller.class)
public class GlobalExceptionHandler {
    @ExceptionHandler(BusinessException.class)
    public Object business(BusinessException e, HttpServletRequest request, RedirectAttributes flash) {
        return back(e.getMessage(), request, flash);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public Object tooLarge(HttpServletRequest request, RedirectAttributes flash) {
        return back("File tải lên quá lớn.", request, flash);
    }

    private Object back(String message, HttpServletRequest request, RedirectAttributes flash) {
        if (request.getRequestURI().startsWith(request.getContextPath() + "/api/")) {
            return ResponseEntity.badRequest().body(Map.of("error", message));
        }
        flash.addFlashAttribute("error", message);
        String referer = request.getHeader("Referer");
        try {
            if (referer != null && request.getServerName().equals(URI.create(referer).getHost())) {
                return "redirect:" + referer;
            }
        } catch (IllegalArgumentException ignored) {
            // referer không hợp lệ
        }
        return "redirect:/";
    }
}
