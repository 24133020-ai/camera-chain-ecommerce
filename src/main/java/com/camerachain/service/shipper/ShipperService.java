package com.camerachain.service.shipper;

import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.ShipperAssignment;
import java.util.List;
import java.util.Map;

public interface ShipperService {
    List<ShipperAssignment> listAssignedOrders(Long shipperId);
    void updateDeliveryStatus(Long assignmentId, Long shipperId, OrderStatus newStatus, String note);
    Map<String, Object> getShipperStats(Long shipperId, String period);
}
