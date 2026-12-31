package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ViewedProductRepository extends JpaRepository<ViewedProduct, Long> {
    Optional<ViewedProduct> findByUserIdAndProductId(Long userId, Long productId);
    Page<ViewedProduct> findByUserIdOrderByViewedAtDesc(Long userId, Pageable pageable);
}
