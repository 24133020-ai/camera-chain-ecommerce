package com.camerachain.dto;

import com.camerachain.entity.RoleName;

/** Thông tin người đăng nhập cho giao diện (biến ${currentUser}). Cố ý không dùng Entity. */
public class CurrentUser {
    private final Long id;
    private final String email;
    private final String fullName;
    private final String avatarUrl;
    private final String coverUrl;
    private final RoleName role;

    public CurrentUser(Long id, String email, String fullName, String avatarUrl, String coverUrl, RoleName role) {
        this.id = id;
        this.email = email;
        this.fullName = fullName;
        this.avatarUrl = avatarUrl;
        this.coverUrl = coverUrl;
        this.role = role;
    }

    public Long getId() { return id; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getRoleName() { return role.name(); }
    public String getAvatarOrDefault() { return avatarUrl == null ? "/images/avatar.svg" : avatarUrl; }
    public String getCoverOrDefault() { return coverUrl == null ? "/images/cover.svg" : coverUrl; }
}
