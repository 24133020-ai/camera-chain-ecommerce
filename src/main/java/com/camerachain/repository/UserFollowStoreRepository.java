package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface UserFollowStoreRepository extends JpaRepository<UserFollowStore, Long> {
    Optional<UserFollowStore> findByUserIdAndStoreId(Long userId, Long storeId);
    boolean existsByUserIdAndStoreId(Long userId, Long storeId);
    long countByStoreId(Long storeId);
    List<UserFollowStore> findByUserIdOrderByCreatedAtDesc(Long userId);
}
