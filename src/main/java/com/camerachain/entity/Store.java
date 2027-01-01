package com.camerachain.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.DynamicUpdate;
import org.hibernate.annotations.Formula;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Entity
@DynamicUpdate
@Table(name = "stores")
public class Store {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "manager_id")
    private User manager;

    @Column(length = 150, nullable = false)
    private String name;

    @Column(length = 1000)
    private String bio;

    @Column(length = 500)
    private String avatarUrl;

    @Column(length = 500)
    private String coverUrl;

    @Column(length = 4000)
    private String featuredImages;

    @Column(name = "is_open")
    private boolean open = true;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private StoreStatus status = StoreStatus.PENDING;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "commission_id")
    private Commission commission;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "level_id")
    private StoreLevel level;

    private double ratingAvg;

    private int ratingCount;

    @Column(precision = 15, scale = 0)
    private BigDecimal wallet = BigDecimal.ZERO;

    private LocalDateTime createdAt = LocalDateTime.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public User getOwner() { return owner; }
    public void setOwner(User owner) { this.owner = owner; }
    public User getManager() { return manager; }
    public void setManager(User manager) { this.manager = manager; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getBio() { return bio; }
    public void setBio(String bio) { this.bio = bio; }
    public String getAvatarUrl() { return avatarUrl; }
    public void setAvatarUrl(String avatarUrl) { this.avatarUrl = avatarUrl; }
    public String getCoverUrl() { return coverUrl; }
    public void setCoverUrl(String coverUrl) { this.coverUrl = coverUrl; }
    public String getFeaturedImages() { return featuredImages; }
    public void setFeaturedImages(String featuredImages) { this.featuredImages = featuredImages; }
    public List<String> getFeaturedImageUrls() {
        return featuredImages == null ? List.of() : featuredImages.lines().filter(url -> !url.isBlank()).toList();
    }
    public boolean isOpen() { return open; }
    public void setOpen(boolean open) { this.open = open; }
    public StoreStatus getStatus() { return status; }
    public void setStatus(StoreStatus status) { this.status = status; }
    public Commission getCommission() { return commission; }
    public void setCommission(Commission commission) { this.commission = commission; }
    public StoreLevel getLevel() { return level; }
    public void setLevel(StoreLevel level) { this.level = level; }
    public double getRatingAvg() { return ratingAvg; }
    public void setRatingAvg(double ratingAvg) { this.ratingAvg = ratingAvg; }
    public int getRatingCount() { return ratingCount; }
    public void setRatingCount(int ratingCount) { this.ratingCount = ratingCount; }
    public BigDecimal getWallet() { return wallet; }
    public void setWallet(BigDecimal wallet) { this.wallet = wallet; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getAvatarOrDefault() { return avatarUrl == null ? "/images/avatar.svg" : avatarUrl; }
    public String getCoverOrDefault() { return coverUrl == null ? "/images/cover.svg" : coverUrl; }
}
