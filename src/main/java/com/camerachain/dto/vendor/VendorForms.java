package com.camerachain.dto.vendor;

import com.camerachain.entity.ComponentType;
import com.camerachain.entity.DiscountType;
import jakarta.validation.constraints.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public final class VendorForms {
    private VendorForms() { }

    public record Shop(@NotBlank @Size(max = 150) String name, @Size(max = 1000) String bio,
                       Long commissionId, Boolean open, MultipartFile avatar, MultipartFile cover,
                       List<MultipartFile> featuredImages, Boolean clearFeaturedImages) { }

    public record ProductEdit(@NotBlank @Size(max = 200) String name,
                              @Size(max = 4000) String description, @NotNull Long categoryId,
                              @NotNull @Positive @Digits(integer = 15, fraction = 0) BigDecimal price,
                              @PositiveOrZero @Digits(integer = 15, fraction = 0) BigDecimal salePrice,
                              @NotNull @PositiveOrZero Integer stock, Integer originalStock,
                              List<Long> styleIds, List<MultipartFile> images,
                              @NotNull ComponentType componentType, @NotBlank @Size(max = 60) String brand,
                              @Size(max = 40) String lensMount, @Size(max = 40) String targetMount,
                              @Size(max = 40) String sensorFormat, @Positive Integer filterThreadMm,
                              @Size(max = 40) String hotShoeType, @Size(max = 40) String batteryCode,
                              @Size(max = 40) String cardSlotType, @Size(max = 40) String focalLength,
                              @Size(max = 20) String maxAperture, @Positive Integer weightGram) { }

    public record VoucherEdit(@NotBlank @Pattern(regexp = "[A-Za-z0-9_-]{2,40}") String code,
                              @NotNull DiscountType discountType,
                              @NotNull @Positive @Digits(integer = 15, fraction = 0) BigDecimal discountValue,
                              @PositiveOrZero @Digits(integer = 15, fraction = 0) BigDecimal minOrder,
                              @Positive @Digits(integer = 15, fraction = 0) BigDecimal maxDiscount,
                              @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime startAt,
                              @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime endAt,
                              @NotNull @Positive Integer quantity) { }

    public record Withdrawal(@NotNull @Positive @Digits(integer = 15, fraction = 0) BigDecimal amount,
                             @NotBlank @Size(max = 250) String bankDetails) { }
}
