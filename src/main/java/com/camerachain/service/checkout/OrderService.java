package com.camerachain.service.checkout;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.dto.CheckoutQuote;
import com.camerachain.entity.Order;
import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.Voucher;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import org.springframework.web.multipart.MultipartFile;

public interface OrderService {
    List<Order> placeOrders(Long userId, CheckoutForm form);
    CheckoutQuote quote(Long userId, CheckoutForm form);
    List<Order> getUserOrders(Long userId, OrderStatus status);
    Order getUserOrderDetail(Long userId, Long orderId);
    void cancelOrder(Long userId, Long orderId);
    void requestReturn(Long userId, Long orderId, String reason, MultipartFile image);
    void changeStatus(Long orderId, OrderStatus next, String note);
    void decideReturn(Long orderId, boolean accept);
    void redeliver(Long orderId);
    int expireUnpaidOrders();
    BigDecimal getPaymentTotal(Long userId, String reference);
    void confirmVnpayPayment(Long userId, String reference, BigDecimal amount);
    void confirmVnpayIpn(String reference, BigDecimal amount);
    Order retryVnpayPayment(Long userId, Long orderId);
    Optional<Voucher> validateVoucher(String code, BigDecimal subtotal, Long storeId);
    BigDecimal calculateDiscount(Voucher voucher, BigDecimal subtotal, BigDecimal shippingFee);
}
