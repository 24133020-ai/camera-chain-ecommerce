package com.camerachain.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.Formula;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Entity
@Table(name = "gear_build_items")
public class GearBuildItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "build_id", nullable = false)
    private GearBuild build;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComponentType slot;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public GearBuild getBuild() { return build; }
    public void setBuild(GearBuild build) { this.build = build; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public ComponentType getSlot() { return slot; }
    public void setSlot(ComponentType slot) { this.slot = slot; }
}
