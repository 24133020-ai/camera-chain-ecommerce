package com.camerachain.service.shipper;

import com.camerachain.entity.Order;
import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.ShipperAssignment;
import java.util.List;
import java.util.Map;

public interface ShipperService {
    /** Nơi gọi phải khóa đơn bằng {@code OrderRepository.lockById} và kiểm tra quyền trước. */
    void assign(Order order, Long shipperId, String note);
    List<ShipperAssignment> listAssignedOrders(Long shipperId);
    void updateDeliveryStatus(Long assignmentId, Long shipperId, OrderStatus newStatus, String note);
    Map<String, Object> getShipperStats(Long shipperId, String period);
}
