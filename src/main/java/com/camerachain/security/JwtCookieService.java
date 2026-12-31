package com.camerachain.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** Lưu JWT của giao diện web trong cookie HttpOnly. */
@Component
public class JwtCookieService {
    public static final String NAME = "AUTH_TOKEN";
    private final JwtTokenProvider provider;
    private final boolean secure;

    public JwtCookieService(JwtTokenProvider provider, @Value("${app.jwt.cookie-secure}") boolean secure) {
        this.provider = provider;
        this.secure = secure;
    }

    public void write(HttpServletRequest request, HttpServletResponse response, AppUserDetails user) {
        add(request, response, provider.createToken(user), provider.getExpirationSeconds());
    }

    public void clear(HttpServletRequest request, HttpServletResponse response) {
        add(request, response, "", 0);
    }

    private void add(HttpServletRequest request, HttpServletResponse response, String value, long maxAge) {
        String path = request.getContextPath().isEmpty() ? "/" : request.getContextPath();
        ResponseCookie cookie = ResponseCookie.from(NAME, value)
                .httpOnly(true).secure(secure).sameSite("Lax").path(path).maxAge(maxAge).build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
