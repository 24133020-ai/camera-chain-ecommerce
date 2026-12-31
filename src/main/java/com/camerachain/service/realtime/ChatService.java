package com.camerachain.service.realtime;

import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.vendor.StoreService;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class ChatService {
    private final StoreService access;
    private final StoreRepository stores;
    private final StoreStaffRepository staff;
    private final UserRepository users;
    private final ChatMessageRepository messages;
    private final NotifyService notify;
    private final ApplicationEventPublisher events;
    private final SimpMessagingTemplate broker;

    public ChatService(StoreService access, StoreRepository stores, StoreStaffRepository staff, UserRepository users,
                       ChatMessageRepository messages, NotifyService notify, ApplicationEventPublisher events,
                       SimpMessagingTemplate broker) {
        this.access = access;
        this.stores = stores;
        this.staff = staff;
        this.users = users;
        this.messages = messages;
        this.notify = notify;
        this.events = events;
        this.broker = broker;
    }

    public record Message(Long id, Long storeId, Long buyerId, Long senderId, String senderName,
                          String content, LocalDateTime sentAt) { }
    private record Delivery(Set<String> emails, Message message) { }

    @Transactional(readOnly = true)
    public Store customerShop(Long customerId, Long storeId) {
        Store store = stores.findByIdAndStatus(storeId, StoreStatus.APPROVED).orElseThrow(ChatService::notFound);
        if (access.isOwner(customerId, store) || staff.existsByStoreIdAndUserId(storeId, customerId)) throw notFound();
        return store;
    }

    @Transactional(readOnly = true)
    public List<ChatMessageRepository.Customer> customers(Long vendorId, Long storeId) {
        Store store = access.requireAccess(vendorId, storeId);
        return messages.customers(storeId, store.getOwner().getId(), PageRequest.of(0, 100));
    }

    @Transactional(readOnly = true)
    public List<Message> history(Long viewer, Long storeId, Long customerId) {
        Long buyer = customerId == null ? viewer : customerId;
        if (customerId == null) customerShop(viewer, storeId);
        else requireConversation(access.requireAccess(viewer, storeId), buyer);
        List<Message> history = new ArrayList<>(messages.history(storeId, buyer, PageRequest.of(0, 50)).stream()
                .map(message -> dto(message, buyer)).toList());
        Collections.reverse(history);
        return history;
    }

    @Transactional
    public void markRead(Long viewer, Long storeId, Long customerId) {
        Long buyer = customerId == null ? viewer : customerId;
        if (customerId == null) customerShop(viewer, storeId);
        else requireConversation(access.requireAccess(viewer, storeId), buyer);
        messages.markRead(storeId, buyer, customerId != null);
    }

    @Transactional
    public Message send(Long senderId, Long storeId, Long customerId, String content) {
        if (storeId == null || content == null || content.strip().isEmpty() || content.strip().length() > 2000) {
            throw new BusinessException("Tin nhắn cần từ 1 đến 2.000 ký tự");
        }
        boolean fromShop = customerId != null;
        Long buyerId = fromShop ? customerId : senderId;
        Store store = fromShop ? access.requireAccess(senderId, storeId) : customerShop(senderId, storeId);
        User buyer = users.lockById(buyerId).orElseThrow(ChatService::notFound);
        User sender = fromShop ? users.findById(senderId).orElseThrow(ChatService::notFound) : buyer;
        if (!sender.isEnabled() || sender.isLocked() || !buyer.isEnabled() || buyer.isLocked()) throw notFound();
        if (fromShop) requireConversation(store, buyerId);
        User recipient = fromShop ? buyer : store.getOwner();
        boolean hasUnread = fromShop ? messages.existsByStoreIdAndReceiverIdAndReadFlagFalse(storeId, buyerId)
                : messages.existsByStoreIdAndSenderIdAndReceiverIdAndReadFlagFalse(storeId, buyerId, recipient.getId());
        var entity = new ChatMessage();
        entity.setSender(sender);
        entity.setReceiver(recipient);
        entity.setStore(store);
        entity.setContent(content.strip());
        messages.save(entity);
        Message item = dto(entity, buyerId);
        Set<String> recipients = new LinkedHashSet<>();
        recipients.add(buyer.getEmail());
        recipients.add(store.getOwner().getEmail());
        staff.findByStoreIdOrderById(storeId).stream().map(StoreStaff::getUser)
                .filter(user -> user.isEnabled() && !user.isLocked()).map(User::getEmail).forEach(recipients::add);
        events.publishEvent(new Delivery(Set.copyOf(recipients), item));
        if (!hasUnread) {
            String link = fromShop ? "/messages/shop/" + storeId
                    : "/vendor/chat?storeId=" + storeId + "&buyerId=" + buyerId;
            notify.create(recipient.getId(), "Tin nhắn mới", "Bạn có tin nhắn trong cuộc trò chuyện với " + store.getName(), link);
        }
        return item;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void deliver(Delivery delivery) {
        delivery.emails().forEach(email -> broker.convertAndSendToUser(email, "/queue/chat", delivery.message()));
    }

    private void requireConversation(Store store, Long buyerId) {
        if (!messages.existsByStoreIdAndSenderIdAndReceiverId(store.getId(), buyerId, store.getOwner().getId())) {
            throw notFound();
        }
    }

    private Message dto(ChatMessage entity, Long buyerId) {
        return new Message(entity.getId(), entity.getStore().getId(), buyerId, entity.getSender().getId(),
                entity.getSender().getFullName(), entity.getContent(), entity.getSentAt());
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy cuộc trò chuyện");
    }
}
