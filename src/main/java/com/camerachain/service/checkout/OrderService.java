package com.camerachain.service.checkout;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.entity.Order;
import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.Voucher;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface OrderService {
    List<Order> placeOrders(Long userId, CheckoutForm form);
    List<Order> getUserOrders(Long userId, OrderStatus status);
    Order getUserOrderDetail(Long userId, Long orderId);
    void cancelOrder(Long userId, Long orderId);
    void requestReturn(Long userId, Long orderId, String reason);
    void confirmVnpayPayment(String vnpTxnRef, boolean success);
    Optional<Voucher> validateVoucher(String code, BigDecimal subtotal, Long storeId);
    BigDecimal calculateDiscount(Voucher voucher, BigDecimal subtotal, BigDecimal shippingFee);
}
