package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface StoreRepository extends JpaRepository<Store, Long> {
    @Modifying
    @Query("update Store s set s.wallet = coalesce(s.wallet, 0) + :delta where s.id = :id")
    int adjustWallet(Long id, java.math.BigDecimal delta);
    List<Store> findByStatusOrderByRatingAvgDesc(StoreStatus status);
    Optional<Store> findByIdAndStatus(Long id, StoreStatus status);
}
