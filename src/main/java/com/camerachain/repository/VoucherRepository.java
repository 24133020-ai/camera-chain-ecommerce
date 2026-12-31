package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface VoucherRepository extends JpaRepository<Voucher, Long> {
    @Modifying
    @Query("update Voucher v set v.used = v.used + 1 where v.id = :id and v.active = true and v.used < v.quantity")
    int redeem(Long id);

    @Modifying
    @Query("update Voucher v set v.used = v.used - 1 where v.id = :id and v.used > 0")
    void restoreUse(Long id);
    Optional<Voucher> findByCodeIgnoreCase(String code);
    List<Voucher> findByActiveTrueOrderByEndAtAsc();
}
