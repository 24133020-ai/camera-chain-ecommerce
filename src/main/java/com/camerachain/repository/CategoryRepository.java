package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface CategoryRepository extends JpaRepository<Category, Long> {
    @Query("select c.id, c.name, c.slug, p.id from Category c left join c.parent p where c.deleted = false order by c.sortOrder, c.id")
    List<Object[]> findMenuRows();
    List<Category> findByDeletedFalseOrderBySortOrder();
    Optional<Category> findBySlugAndDeletedFalse(String slug);
}
