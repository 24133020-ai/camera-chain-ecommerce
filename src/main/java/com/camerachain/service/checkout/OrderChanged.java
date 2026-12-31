package com.camerachain.service.checkout;

import com.camerachain.entity.OrderStatus;

public record OrderChanged(Long orderId, Long storeId, Long buyerId, Long ownerId, OrderStatus status, boolean newOrder) {
}
