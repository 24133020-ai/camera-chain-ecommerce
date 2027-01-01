package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface ProductRepository extends JpaRepository<Product, Long>, JpaSpecificationExecutor<Product> {
    Page<Product> findByStoreIdOrderByIdDesc(Long storeId, Pageable page);
    Optional<Product> findByIdAndStoreId(Long id, Long storeId);

    @Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from Product p where p.id = :id and p.store.id = :storeId")
    Optional<Product> lockByIdAndStoreId(Long id, Long storeId);
    @Modifying
    @Query("update Product p set p.stock = p.stock - :quantity "
            + "where p.id = :id and p.stock >= :quantity")
    int reserveStock(Long id, int quantity);

    @Modifying
    @Query("update Product p set p.stock = p.stock + :quantity where p.id = :id")
    void restoreStock(Long id, int quantity);

    @Modifying
    @Query("update Product p set p.soldCount = p.soldCount + :quantity where p.id = :id")
    void incrementSold(Long id, int quantity);

    @Modifying
    @Query("update Product p set p.soldCount = case when p.soldCount >= :quantity then p.soldCount - :quantity else 0 end where p.id = :id")
    void decrementSold(Long id, int quantity);
    @Query("select p from Product p where p.status = com.camerachain.entity.ProductStatus.APPROVED and p.active = true "
         + "and p.store.status = com.camerachain.entity.StoreStatus.APPROVED and p.category.deleted = false "
         + "and p.soldCount > :min order by p.soldCount desc, p.id desc")
    Page<Product> findBestSellers(@Param("min") int min, Pageable pageable);

    @Query("select distinct s.brand from ProductCameraSpec s order by s.brand")
    List<String> findBrands();

    @Query("select distinct s.lensMount from ProductCameraSpec s where s.lensMount is not null order by s.lensMount")
    List<String> findLensMounts();
}
