package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    Page<Review> findByProductIdOrderByCreatedAtDesc(Long productId, Pageable pageable);
    boolean existsByOrderItemId(Long orderItemId);
    long countByProductId(Long productId);

    @Query("select coalesce(avg(r.rating * 1.0), 0) from Review r where r.product.id = :id")
    double averageByProduct(@Param("id") Long productId);

    @Query("select coalesce(avg(r.rating * 1.0), 0) from Review r where r.product.store.id = :id")
    double averageByStore(@Param("id") Long storeId);

    @Query("select count(r) from Review r where r.product.store.id = :id")
    long countByStore(@Param("id") Long storeId);
}
