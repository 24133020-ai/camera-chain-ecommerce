package com.camerachain.entity;

import jakarta.persistence.*;
import org.hibernate.annotations.Formula;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

@Entity
@Table(name = "product_camera_specs")
public class ProductCameraSpec {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "product_id", nullable = false, unique = true)
    private Product product;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ComponentType componentType;

    @Column(length = 60, nullable = false)
    private String brand;

    @Column(length = 40)
    private String lensMount;

    @Column(length = 40)
    private String targetMount;

    @Column(length = 40)
    private String sensorFormat;

    private Integer filterThreadMm;

    @Column(length = 40)
    private String hotShoeType;

    @Column(length = 40)
    private String batteryCode;

    @Column(length = 40)
    private String cardSlotType;

    @Column(length = 40)
    private String focalLength;

    @Column(length = 20)
    private String maxAperture;

    private Integer weightGram;

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Product getProduct() { return product; }
    public void setProduct(Product product) { this.product = product; }
    public ComponentType getComponentType() { return componentType; }
    public void setComponentType(ComponentType componentType) { this.componentType = componentType; }
    public String getBrand() { return brand; }
    public void setBrand(String brand) { this.brand = brand; }
    public String getLensMount() { return lensMount; }
    public void setLensMount(String lensMount) { this.lensMount = lensMount; }
    public String getTargetMount() { return targetMount; }
    public void setTargetMount(String targetMount) { this.targetMount = targetMount; }
    public String getSensorFormat() { return sensorFormat; }
    public void setSensorFormat(String sensorFormat) { this.sensorFormat = sensorFormat; }
    public Integer getFilterThreadMm() { return filterThreadMm; }
    public void setFilterThreadMm(Integer filterThreadMm) { this.filterThreadMm = filterThreadMm; }
    public String getHotShoeType() { return hotShoeType; }
    public void setHotShoeType(String hotShoeType) { this.hotShoeType = hotShoeType; }
    public String getBatteryCode() { return batteryCode; }
    public void setBatteryCode(String batteryCode) { this.batteryCode = batteryCode; }
    public String getCardSlotType() { return cardSlotType; }
    public void setCardSlotType(String cardSlotType) { this.cardSlotType = cardSlotType; }
    public String getFocalLength() { return focalLength; }
    public void setFocalLength(String focalLength) { this.focalLength = focalLength; }
    public String getMaxAperture() { return maxAperture; }
    public void setMaxAperture(String maxAperture) { this.maxAperture = maxAperture; }
    public Integer getWeightGram() { return weightGram; }
    public void setWeightGram(Integer weightGram) { this.weightGram = weightGram; }
}
