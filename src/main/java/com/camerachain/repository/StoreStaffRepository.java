package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface StoreStaffRepository extends JpaRepository<StoreStaff, Long> {
    List<StoreStaff> findByUserIdOrderByStoreId(Long userId);
    List<StoreStaff> findByStoreIdOrderById(Long storeId);
    Optional<StoreStaff> findByStoreIdAndUserId(Long storeId, Long userId);
    boolean existsByStoreIdAndUserId(Long storeId, Long userId);
    boolean existsByUserId(Long userId);
}
