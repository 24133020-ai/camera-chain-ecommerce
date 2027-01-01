package com.camerachain.service.vendor;

import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.realtime.NotifyService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
@Transactional(readOnly = true)
public class VendorOrderService {
    private final StoreService stores;
    private final OrderRepository orders;
    private final UserRepository users;
    private final ShipperAssignmentRepository assignments;
    private final OrderService checkout;
    private final NotifyService notifications;

    public VendorOrderService(StoreService stores, OrderRepository orders, UserRepository users,
                              ShipperAssignmentRepository assignments, OrderService checkout,
                              NotifyService notifications) {
        this.stores = stores;
        this.orders = orders;
        this.users = users;
        this.assignments = assignments;
        this.checkout = checkout;
        this.notifications = notifications;
    }

    public Page<Order> list(Long userId, Long storeId, OrderStatus status, Pageable page) {
        stores.requireAccess(userId, storeId);
        return status == null ? orders.findByStoreIdOrderByCreatedAtDesc(storeId, page)
                : orders.findByStoreIdAndStatusOrderByCreatedAtDesc(storeId, status, page);
    }

    public Order detail(Long userId, Long storeId, Long orderId) {
        stores.requireAccess(userId, storeId);
        return orders.findByIdAndStoreId(orderId, storeId).orElseThrow(VendorOrderService::notFound);
    }

    public Optional<ShipperAssignment> assignment(Long userId, Long storeId, Long orderId) {
        detail(userId, storeId, orderId);
        return assignments.findFirstByOrderIdOrderByIdDesc(orderId);
    }

    public List<User> availableShippers(Long userId, Long storeId) {
        stores.requireAccess(userId, storeId);
        return users.findByRoleNameAndEnabledTrueAndLockedFalseOrderByFullName(RoleName.SHIPPER);
    }

    @Transactional
    public void confirm(Long userId, Long storeId, Long orderId) {
        checkLockedOrder(userId, storeId, orderId);
        checkout.changeStatus(orderId, OrderStatus.CONFIRMED, null);
    }

    @Transactional
    public void cancel(Long userId, Long storeId, Long orderId, String note) {
        checkLockedOrder(userId, storeId, orderId);
        if (note == null || note.isBlank()) throw new BusinessException("Nhập lý do hủy đơn");
        checkout.changeStatus(orderId, OrderStatus.CANCELLED, note);
    }

    @Transactional
    public void decideReturn(Long userId, Long storeId, Long orderId, boolean accept) {
        checkLockedOrder(userId, storeId, orderId);
        checkout.decideReturn(orderId, accept);
    }

    @Transactional
    public void assign(Long userId, Long storeId, Long orderId, Long shipperId) {
        Order order = checkLockedOrder(userId, storeId, orderId);
        if (order.getStatus() != OrderStatus.CONFIRMED) throw new BusinessException("Chỉ phân công đơn đã xác nhận");
        User shipper = users.findById(shipperId)
                .filter(user -> user.isEnabled() && !user.isLocked() && user.getRole().getName() == RoleName.SHIPPER)
                .orElseThrow(() -> new BusinessException("Tài khoản giao hàng không hợp lệ"));
        ShipperAssignment assignment = assignments.findFirstByOrderIdOrderByIdDesc(orderId)
                .orElseGet(ShipperAssignment::new);
        boolean shipperChanged = assignment.getShipper() == null || !shipperId.equals(assignment.getShipper().getId());
        assignment.setOrder(order);
        assignment.setShipper(shipper);
        assignment.setAssignedAt(LocalDateTime.now());
        assignments.save(assignment);
        if (shipperChanged) {
            notifications.create(shipperId, "Có đơn giao mới",
                    "Bạn được phân công giao đơn #" + orderId, "/shipper");
        }
    }

    private Order checkLockedOrder(Long userId, Long storeId, Long orderId) {
        stores.requireAccess(userId, storeId);
        return orders.lockById(orderId).filter(order -> order.getStore().getId().equals(storeId))
                .orElseThrow(VendorOrderService::notFound);
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy đơn hàng trong cửa hàng");
    }
}
