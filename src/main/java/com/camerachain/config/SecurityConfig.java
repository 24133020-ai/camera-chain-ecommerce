package com.camerachain.config;

import com.camerachain.security.*;
import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.web.util.UriUtils;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain filterChain(HttpSecurity http, JwtTokenProvider provider,
                                    CustomUserDetailsService userDetailsService,
                                    JwtCookieService cookies) throws Exception {
        SecurityContextRepository contextRepository = new RequestAttributeSecurityContextRepository();
        // Nạp CSRF token ngay đầu request để cookie luôn được ghi trước khi trang được gửi đi
        CsrfTokenRequestAttributeHandler csrfHandler = new org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler();
        csrfHandler.setCsrfRequestAttributeName(null);

        http
            // JWT nên không dùng HttpSession để giữ đăng nhập
            .securityContext(c -> c.securityContextRepository(contextRepository))
            .requestCache(c -> c.disable())
            .formLogin(f -> f.disable())
            .httpBasic(b -> b.disable())
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(csrfHandler)
                .ignoringRequestMatchers("/api/auth/login", "/checkout/vnpay-ipn")
                .ignoringRequestMatchers(r -> {
                    String h = r.getHeader("Authorization");
                    return h != null && h.startsWith("Bearer ");
                }))
            .authorizeHttpRequests(auth -> auth
                .dispatcherTypeMatchers(DispatcherType.ERROR, DispatcherType.FORWARD).permitAll()
                .requestMatchers("/css/**", "/js/**", "/images/**", "/webjars/**", "/uploads/**", "/favicon.ico", "/error").permitAll()
                .requestMatchers("/", "/products/**", "/category/**", "/stores/**", "/users/**", "/gear-builder").permitAll()
                .requestMatchers("/login", "/register", "/verify-otp", "/resend-otp", "/forgot-password", "/reset-password").permitAll()
                .requestMatchers("/api/auth/login", "/api/products/**", "/checkout/vnpay-ipn").permitAll()
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .requestMatchers("/manager/**").hasAnyRole("MANAGER", "ADMIN")
                .requestMatchers("/vendor/register").authenticated()   // User đăng ký mở shop (TV3)
                .requestMatchers("/vendor/**").hasRole("VENDOR")
                .requestMatchers("/shipper/**").hasRole("SHIPPER")
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((request, response, ex) -> {
                    String path = request.getRequestURI().substring(request.getContextPath().length());
                    if (path.startsWith("/api/")) {
                        response.sendError(401);
                    } else if (path.matches("^/(admin|manager|vendor|shipper)(/.*)?$")) {
                        response.sendError(403);
                    } else {
                        response.sendRedirect(request.getContextPath() + "/login?next="
                                + UriUtils.encodeQueryParam(path, StandardCharsets.UTF_8));
                    }
                })
                .accessDeniedHandler((request, response, ex) -> response.sendError(403)))
            .logout(l -> l
                .logoutUrl("/logout")
                .addLogoutHandler((request, response, authentication) -> cookies.clear(request, response))
                .logoutSuccessUrl("/login?logout"))
            .addFilterBefore(new JwtAuthenticationFilter(provider, userDetailsService, contextRepository),
                    UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }
}
