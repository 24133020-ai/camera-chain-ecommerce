package com.camerachain.repository;

import com.camerachain.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface OrderRepository extends JpaRepository<Order, Long> {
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
}
