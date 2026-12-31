package com.camerachain.controller.api;

import com.camerachain.dto.LoginForm;
import com.camerachain.dto.ProductPage;
import com.camerachain.dto.SearchCriteria;
import com.camerachain.security.AppUserDetails;
import com.camerachain.security.JwtTokenProvider;
import com.camerachain.service.BusinessException;
import com.camerachain.service.auth.AuthService;
import com.camerachain.service.catalog.ProductQueryService;
import com.camerachain.service.user.InteractionService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import java.util.Map;

/** REST API cho AJAX và client dùng JWT (header Authorization: Bearer <token>). */
@RestController
@RequestMapping("/api")
public class ApiController {
    private final AuthService auth;
    private final JwtTokenProvider jwt;
    private final ProductQueryService catalog;
    private final InteractionService interactions;

    public ApiController(AuthService auth, JwtTokenProvider jwt, ProductQueryService catalog,
                         InteractionService interactions) {
        this.auth = auth;
        this.jwt = jwt;
        this.catalog = catalog;
        this.interactions = interactions;
    }

    @PostMapping("/auth/login")
    public ResponseEntity<?> login(@Valid @RequestBody LoginForm form) {
        try {
            AppUserDetails user = auth.authenticate(form.getEmail(), form.getPassword());
            return ResponseEntity.ok(Map.of("token", jwt.createToken(user), "tokenType", "Bearer",
                    "expiresIn", jwt.getExpirationSeconds(), "role", user.getRole()));
        } catch (BusinessException e) {
            return ResponseEntity.status(401).body(Map.of("error", e.getMessage()));
        }
    }

    @GetMapping("/user/me")
    public Map<String, Object> me(@AuthenticationPrincipal AppUserDetails me) {
        return Map.of("id", me.getId(), "email", me.getUsername(), "role", me.getRole());
    }

    @GetMapping("/products")
    public ProductPage search(SearchCriteria criteria) {
        return ProductPage.of(catalog.search(criteria));
    }

    @GetMapping("/user/products/top")
    public ProductPage top(@RequestParam(defaultValue = "newest") String type,
                           @RequestParam(defaultValue = "0") int page) {
        return ProductPage.of(catalog.top(type, page));
    }

    @PostMapping("/user/favorites/{productId}")
    public Map<String, Boolean> favorite(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long productId) {
        return Map.of("active", interactions.toggleFavorite(me.getId(), productId));
    }

    @PostMapping("/user/follows/{storeId}")
    public Map<String, Boolean> follow(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId) {
        return Map.of("active", interactions.toggleFollow(me.getId(), storeId));
    }
}
