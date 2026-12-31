package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface CartItemRepository extends JpaRepository<CartItem, Long> {
    List<CartItem> findByCartIdOrderByIdAsc(Long cartId);
    Optional<CartItem> findByCartIdAndProductIdAndStyleValueId(Long cartId, Long productId, Long styleValueId);
    Optional<CartItem> findByCartIdAndProductIdAndStyleValueIsNull(Long cartId, Long productId);
    List<CartItem> findByCartIdAndSelectedTrue(Long cartId);
    void deleteByCartIdAndIdIn(Long cartId, List<Long> ids);
    long countByCartId(Long cartId);
}
