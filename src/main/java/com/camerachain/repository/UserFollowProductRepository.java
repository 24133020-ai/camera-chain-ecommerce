package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface UserFollowProductRepository extends JpaRepository<UserFollowProduct, Long> {
    Optional<UserFollowProduct> findByUserIdAndProductId(Long userId, Long productId);
    boolean existsByUserIdAndProductId(Long userId, Long productId);
    long countByProductId(Long productId);
    Page<UserFollowProduct> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);
}
