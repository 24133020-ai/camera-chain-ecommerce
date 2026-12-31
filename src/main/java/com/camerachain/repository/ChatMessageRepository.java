package com.camerachain.repository;

import com.camerachain.entity.ChatMessage;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ChatMessageRepository extends JpaRepository<ChatMessage, Long> {
    @Query("select m from ChatMessage m where m.store.id = :storeId and "
            + "(m.sender.id = :buyerId or m.receiver.id = :buyerId) order by m.id desc")
    List<ChatMessage> history(Long storeId, Long buyerId, Pageable page);

    boolean existsByStoreIdAndSenderIdAndReceiverId(Long storeId, Long senderId, Long receiverId);
    boolean existsByStoreIdAndSenderIdAndReceiverIdAndReadFlagFalse(Long storeId, Long senderId, Long receiverId);
    boolean existsByStoreIdAndReceiverIdAndReadFlagFalse(Long storeId, Long receiverId);

    @Modifying
    @Query("update ChatMessage m set m.readFlag = true where m.store.id = :storeId and m.readFlag = false and "
            + "((:shop = true and m.sender.id = :buyerId) or (:shop = false and m.receiver.id = :buyerId))")
    void markRead(Long storeId, Long buyerId, boolean shop);

    @Query("select m.sender.id as id, m.sender.fullName as name, max(m.id) as lastMessage "
            + "from ChatMessage m where m.store.id = :storeId and m.receiver.id = :ownerId "
            + "group by m.sender.id, m.sender.fullName order by max(m.id) desc")
    List<Customer> customers(Long storeId, Long ownerId, Pageable page);

    interface Customer {
        Long getId();
        String getName();
        Long getLastMessage();
    }
}
