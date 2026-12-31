package com.camerachain.dto;

import com.camerachain.entity.Product;
import org.springframework.data.domain.Page;
import java.math.BigDecimal;
import java.util.List;

/** Dữ liệu sản phẩm trả về cho API (không trả thẳng Entity). */
public record ProductPage(List<Item> items, int page, int totalPages, long totalItems) {
    public record Item(Long id, String name, BigDecimal price, BigDecimal originalPrice, String image,
                       double rating, int ratingCount, int sold, String store) {}

    public static ProductPage of(Page<Product> page) {
        List<Item> items = page.getContent().stream().map(p -> new Item(p.getId(), p.getName(), p.getCurrentPrice(),
                p.getPrice(), p.getMainImage(), p.getRatingAvg(), p.getRatingCount(), p.getSoldCount(),
                p.getStore().getName())).toList();
        return new ProductPage(items, page.getNumber(), page.getTotalPages(), page.getTotalElements());
    }
}
