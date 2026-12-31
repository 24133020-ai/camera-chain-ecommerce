package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {
    List<Delivery> findByActiveTrueAndDeletedFalse();
}
