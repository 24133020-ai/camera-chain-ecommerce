package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface UserRepository extends JpaRepository<User, Long> {
    Optional<User> findByEmailIgnoreCase(String email);
    List<User> findByRoleNameAndEnabledTrueAndLockedFalseOrderByFullName(RoleName role);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(Long id);

    @Query("select new com.camerachain.dto.CurrentUser(u.id, u.email, u.fullName, u.avatarUrl, u.coverUrl, r.name) "
         + "from User u join u.role r where u.id = :id")
    Optional<com.camerachain.dto.CurrentUser> findCurrent(@Param("id") Long id);
}
