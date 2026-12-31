package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    @Query("select oi from OrderItem oi where oi.order.user.id = :userId and oi.product.id = :productId "
         + "and oi.order.status = com.camerachain.entity.OrderStatus.DELIVERED "
         + "and not exists (select r.id from Review r where r.orderItem = oi) order by oi.id desc")
    List<OrderItem> findReviewable(@Param("userId") Long userId, @Param("productId") Long productId);
}
