package com.camerachain.repository;

import com.camerachain.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.time.LocalDateTime;
import java.util.*;

public interface OrderRepository extends JpaRepository<Order, Long> {
    Page<Order> findByStoreIdOrderByCreatedAtDesc(Long storeId, Pageable page);
    Page<Order> findByStoreIdAndStatusOrderByCreatedAtDesc(Long storeId, OrderStatus status, Pageable page);
    Optional<Order> findByIdAndStoreId(Long id, Long storeId);

    @Query("select o.status as status, count(o) as total from Order o where o.store.id = :storeId "
            + "and o.createdAt >= :from and o.createdAt < :until group by o.status")
    List<StatusCount> countByStatus(Long storeId, LocalDateTime from, LocalDateTime until);

    interface StatusCount {
        OrderStatus getStatus();
        long getTotal();
    }
    List<Order> findByUserIdOrderByCreatedAtDesc(Long userId);
    List<Order> findByUserIdAndStatusOrderByCreatedAtDesc(Long userId, OrderStatus status);
    Optional<Order> findByIdAndUserId(Long id, Long userId);

    @Query("select o.vnpTxnRef from Order o where o.id = :orderId and o.user.id = :userId")
    Optional<String> findPaymentReference(Long orderId, Long userId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.vnpTxnRef = :reference order by o.id")
    List<Order> lockByPaymentReference(@Param("reference") String reference);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :id")
    Optional<Order> lockById(@Param("id") Long id);

    @Query("select o.id from Order o where o.status = :status and o.paymentStatus = :paymentStatus "
            + "and o.paymentMethod <> :excludedMethod and o.createdAt < :cutoff order by o.id")
    List<Long> findOrderIdsBefore(OrderStatus status, PaymentStatus paymentStatus, PaymentMethod excludedMethod,
                                  LocalDateTime cutoff);
}
