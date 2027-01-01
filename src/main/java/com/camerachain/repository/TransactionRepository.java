package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select t from Transaction t where t.id = :id")
    Optional<Transaction> lockById(Long id);

    @Query("select t from Transaction t where t.store.id = :storeId and t.type <> 'VNPAY_ATTEMPT' order by t.id desc")
    Page<Transaction> findWalletEntries(Long storeId, Pageable page);

    @Query("select sum(t.amount) from Transaction t where t.store.id = :storeId and t.type = 'WITHDRAW' and t.status = 'PENDING'")
    Optional<java.math.BigDecimal> sumPendingWithdrawals(Long storeId);

    List<Transaction> findByStoreIdAndTypeInAndCreatedAtGreaterThanEqualOrderByCreatedAt(
            Long storeId, Collection<String> types, java.time.LocalDateTime since);
    Optional<Transaction> findFirstByOrderIdAndType(Long orderId, String type);
    List<Transaction> findByTypeAndNoteOrderByOrderId(String type, String note);
    boolean existsByOrderIdAndTypeInAndNote(Long orderId, Collection<String> types, String note);
}
