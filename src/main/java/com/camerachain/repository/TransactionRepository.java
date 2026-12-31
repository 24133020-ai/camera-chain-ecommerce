package com.camerachain.repository;

import com.camerachain.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.*;

public interface TransactionRepository extends JpaRepository<Transaction, Long> {
    Optional<Transaction> findFirstByOrderIdAndType(Long orderId, String type);
    List<Transaction> findByTypeAndNoteOrderByOrderId(String type, String note);
    boolean existsByOrderIdAndTypeInAndNote(Long orderId, Collection<String> types, String note);
}
