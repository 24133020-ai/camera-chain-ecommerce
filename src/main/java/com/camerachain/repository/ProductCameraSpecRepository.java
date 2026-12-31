package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ProductCameraSpecRepository extends JpaRepository<ProductCameraSpec, Long> {
    List<ProductCameraSpec> findByComponentType(ComponentType componentType);
    Optional<ProductCameraSpec> findByProductId(Long productId);
    List<ProductCameraSpec> findByComponentTypeAndLensMountAndTargetMount(ComponentType componentType, String lensMount, String targetMount);
}
