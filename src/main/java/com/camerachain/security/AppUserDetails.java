package com.camerachain.security;

import com.camerachain.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import java.util.Collection;
import java.util.List;

/** Thông tin người đăng nhập. Controller lấy bằng @AuthenticationPrincipal AppUserDetails me. */
public class AppUserDetails implements UserDetails {
    private final Long id;
    private final String email;
    private final String password;
    private final String role;
    private final boolean enabled;
    private final boolean locked;
    private final int tokenVersion;

    public AppUserDetails(User u) {
        this.id = u.getId();
        this.email = u.getEmail();
        this.password = u.getPassword();
        this.role = u.getRole().getName().name();
        this.enabled = u.isEnabled();
        this.locked = u.isLocked();
        this.tokenVersion = u.getTokenVersion();
    }

    public Long getId() { return id; }
    public String getRole() { return role; }
    public int getTokenVersion() { return tokenVersion; }

    @Override public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }
    @Override public String getUsername() { return email; }
    @Override public String getPassword() { return password; }
    @Override public boolean isEnabled() { return enabled; }
    @Override public boolean isAccountNonLocked() { return !locked; }
    @Override public boolean isAccountNonExpired() { return true; }
    @Override public boolean isCredentialsNonExpired() { return true; }
}
