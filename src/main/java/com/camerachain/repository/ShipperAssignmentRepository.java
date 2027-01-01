package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ShipperAssignmentRepository extends JpaRepository<ShipperAssignment, Long> {
    Optional<ShipperAssignment> findFirstByOrderIdOrderByIdDesc(Long orderId);

    @Query("select sa.order.id from ShipperAssignment sa where sa.id = :id")
    Optional<Long> findOrderId(Long id);
}
