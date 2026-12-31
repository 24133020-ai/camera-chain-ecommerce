package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface VoucherRepository extends JpaRepository<Voucher, Long> {
    List<Voucher> findByStoreIdAndScopeOrderByIdDesc(Long storeId, VoucherScope scope);
    Optional<Voucher> findByIdAndStoreIdAndScope(Long id, Long storeId, VoucherScope scope);
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from Voucher v where v.id = :id and v.store.id = :storeId and v.scope = :scope")
    Optional<Voucher> lockShopVoucher(Long id, Long storeId, VoucherScope scope);

    @Modifying
    @Query("update Voucher v set v.used = v.used + 1 where v.id = :id and v.active = true and v.used < v.quantity")
    int redeem(Long id);

    @Modifying
    @Query("update Voucher v set v.used = v.used - 1 where v.id = :id and v.used > 0")
    void restoreUse(Long id);
    Optional<Voucher> findByCodeIgnoreCase(String code);
    List<Voucher> findByActiveTrueOrderByEndAtAsc();
}
