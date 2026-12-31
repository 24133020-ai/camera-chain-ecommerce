package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    @Query("select i.product.name as name, sum(i.quantity) as quantity from OrderItem i "
            + "where i.order.store.id = :storeId and i.order.status = :status and i.order.updatedAt >= :since "
            + "group by i.product.id, i.product.name order by sum(i.quantity) desc, i.product.id")
    List<TopProduct> findTopProducts(Long storeId, OrderStatus status, java.time.LocalDateTime since, Pageable page);

    interface TopProduct {
        String getName();
        long getQuantity();
    }
    @Query("select oi from OrderItem oi where oi.order.user.id = :userId and oi.product.id = :productId "
         + "and oi.order.status = com.camerachain.entity.OrderStatus.DELIVERED "
         + "and not exists (select r.id from Review r where r.orderItem = oi) order by oi.id desc")
    List<OrderItem> findReviewable(@Param("userId") Long userId, @Param("productId") Long productId);
}
