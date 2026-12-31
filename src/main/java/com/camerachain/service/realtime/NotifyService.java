package com.camerachain.service.realtime;

import com.camerachain.entity.Notification;
import com.camerachain.entity.OrderStatus;
import com.camerachain.repository.NotificationRepository;
import com.camerachain.repository.UserRepository;
import com.camerachain.service.checkout.OrderChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class NotifyService {
    private final NotificationRepository notifications;
    private final UserRepository users;
    private final ApplicationEventPublisher events;
    private final SimpMessagingTemplate broker;

    public NotifyService(NotificationRepository notifications, UserRepository users,
                         ApplicationEventPublisher events, SimpMessagingTemplate broker) {
        this.notifications = notifications;
        this.users = users;
        this.events = events;
        this.broker = broker;
    }

    public record Item(Long id, String title, String content, String link, boolean read, LocalDateTime createdAt) { }
    public record Inbox(List<Item> items, long unread) { }
    private record Delivery(String email, Item item) { }

    @Transactional(readOnly = true)
    public Inbox list(Long userId) {
        return new Inbox(notifications.findByUserIdOrderByIdDesc(userId, PageRequest.of(0, 25))
                .stream().map(this::item).toList(), notifications.countByUserIdAndReadFlagFalse(userId));
    }

    @Transactional
    public void markRead(Long userId) {
        notifications.markAllRead(userId);
    }

    @Transactional
    public void create(Long userId, String title, String content, String link) {
        users.findById(userId).ifPresent(user -> {
            Notification notification = new Notification();
            notification.setUser(user);
            notification.setTitle(title);
            notification.setContent(content);
            notification.setLink(link);
            notifications.save(notification);
            events.publishEvent(new Delivery(user.getEmail(), item(notification)));
        });
    }

    @TransactionalEventListener(phase = TransactionPhase.BEFORE_COMMIT)
    public void onOrder(OrderChanged event) {
        String orderPage = "/user/orders/" + event.orderId();
        String vendorPage = "/vendor/orders/" + event.orderId() + "?storeId=" + event.storeId();
        if (event.newOrder()) {
            create(event.ownerId(), "Có đơn hàng mới", "Cửa hàng có đơn #" + event.orderId(), vendorPage);
            return;
        }
        String status = switch (event.status()) {
            case CONFIRMED -> "đã xác nhận";
            case PICKED_UP -> "đã lấy hàng";
            case SHIPPING -> "đang giao";
            case DELIVERED -> "đã giao";
            case CANCELLED -> "đã hủy";
            case RETURN_REFUND -> "cập nhật trả hàng";
            default -> "đã cập nhật";
        };
        create(event.buyerId(), "Cập nhật đơn hàng", "Đơn #" + event.orderId() + " " + status, orderPage);
        if (event.status() == OrderStatus.CANCELLED || event.status() == OrderStatus.RETURN_REFUND) {
            create(event.ownerId(), "Cập nhật đơn cửa hàng", "Đơn #" + event.orderId() + " " + status, vendorPage);
        }
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void deliver(Delivery delivery) {
        broker.convertAndSendToUser(delivery.email(), "/queue/notify", delivery.item());
    }

    private Item item(Notification entity) {
        return new Item(entity.getId(), entity.getTitle(), entity.getContent(), entity.getLink(),
                entity.isReadFlag(), entity.getCreatedAt());
    }
}
