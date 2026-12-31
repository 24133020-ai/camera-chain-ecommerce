package com.camerachain.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.filter.OncePerRequestFilter;
import java.io.IOException;

/** Đọc JWT từ header "Authorization: Bearer ..." hoặc từ cookie, rồi nạp người dùng vào SecurityContext. */
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtTokenProvider provider;
    private final CustomUserDetailsService userDetailsService;
    private final SecurityContextRepository contextRepository;

    public JwtAuthenticationFilter(JwtTokenProvider provider, CustomUserDetailsService userDetailsService,
                                   SecurityContextRepository contextRepository) {
        this.provider = provider;
        this.userDetailsService = userDetailsService;
        this.contextRepository = contextRepository;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.startsWith("/css/") || path.startsWith("/js/") || path.startsWith("/images/")
                || path.startsWith("/webjars/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = resolve(request);
        if (token != null) {
            provider.parse(token).ifPresent(claims -> authenticate(claims, request, response));
        }
        chain.doFilter(request, response);
    }

    private void authenticate(Claims claims, HttpServletRequest request, HttpServletResponse response) {
        try {
            AppUserDetails user = (AppUserDetails) userDetailsService.loadUserByUsername(claims.getSubject());
            Integer version = claims.get("ver", Integer.class);
            // Tài khoản bị khóa hoặc đã đổi mật khẩu thì token cũ không còn giá trị
            if (!user.isEnabled() || !user.isAccountNonLocked()
                    || version == null || version != user.getTokenVersion()) {
                return;
            }
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
            SecurityContextHolder.setContext(context);
            contextRepository.saveContext(context, request, response);
        } catch (UsernameNotFoundException ignored) {
            // tài khoản đã bị xóa: coi như chưa đăng nhập
        }
    }

    private String resolve(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            return header.substring(7);
        }
        if (request.getCookies() != null) {
            for (Cookie cookie : request.getCookies()) {
                if (JwtCookieService.NAME.equals(cookie.getName())) return cookie.getValue();
            }
        }
        return null;
    }
}
