package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface GearBuildRepository extends JpaRepository<GearBuild, Long> {
    List<GearBuild> findByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<GearBuild> findByIdAndUserId(Long id, Long userId);
}
