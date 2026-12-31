package com.camerachain.service.impl;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.checkout.OrderService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class OrderServiceImpl implements OrderService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserRepository userRepository;
    private final UserAddressRepository addressRepository;
    private final DeliveryRepository deliveryRepository;
    private final VoucherRepository voucherRepository;
    private final TransactionRepository transactionRepository;

    public OrderServiceImpl(CartRepository cartRepository,
                            CartItemRepository cartItemRepository,
                            OrderRepository orderRepository,
                            ProductRepository productRepository,
                            UserRepository userRepository,
                            UserAddressRepository addressRepository,
                            DeliveryRepository deliveryRepository,
                            VoucherRepository voucherRepository,
                            TransactionRepository transactionRepository) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.userRepository = userRepository;
        this.addressRepository = addressRepository;
        this.deliveryRepository = deliveryRepository;
        this.voucherRepository = voucherRepository;
        this.transactionRepository = transactionRepository;
    }

    @Override
    @Transactional
    public List<Order> placeOrders(Long userId, CheckoutForm form) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("Giỏ hàng của bạn đang trống"));
        List<CartItem> selected = cartItemRepository.findByCartIdAndSelectedTrue(cart.getId());
        if (selected.isEmpty()) {
            throw new BusinessException("Vui lòng chọn ít nhất một sản phẩm để đặt hàng");
        }

        UserAddress address = addressRepository.findById(form.getAddressId())
                .filter(a -> a.getUser().getId().equals(userId))
                .orElseThrow(() -> new NotFoundException("Địa chỉ nhận hàng không hợp lệ"));
        Delivery delivery = deliveryRepository.findById(form.getDeliveryId())
                .orElseThrow(() -> new NotFoundException("Đơn vị vận chuyển không hợp lệ"));

        // Kiểm tra tồn kho trước khi tạo đơn
        for (CartItem item : selected) {
            Product p = item.getProduct();
            if (!p.isActive() || p.getStatus() != ProductStatus.APPROVED) {
                throw new BusinessException("Sản phẩm '" + p.getName() + "' hiện ngừng kinh doanh");
            }
            if (p.getStock() < item.getQuantity()) {
                throw new BusinessException("Sản phẩm '" + p.getName() + "' chỉ còn " + p.getStock() + " trong kho");
            }
        }

        // Nhóm sản phẩm theo từng cửa hàng -> tạo mỗi shop 1 đơn hàng
        Map<Long, List<CartItem>> byStore = new LinkedHashMap<>();
        for (CartItem item : selected) {
            byStore.computeIfAbsent(item.getProduct().getStore().getId(), k -> new ArrayList<>()).add(item);
        }

        String sharedTxnRef = form.getPaymentMethod() == PaymentMethod.COD
                ? null
                : "CC" + System.currentTimeMillis() + userId;

        boolean voucherUsed = false;
        List<Order> createdOrders = new ArrayList<>();
        String fullAddress = address.getFullAddress();

        for (List<CartItem> storeItems : byStore.values()) {
            Store store = storeItems.get(0).getProduct().getStore();
            BigDecimal subtotal = BigDecimal.ZERO;
            for (CartItem ci : storeItems) {
                subtotal = subtotal.add(ci.getProduct().getCurrentPrice()
                        .multiply(BigDecimal.valueOf(ci.getQuantity())));
            }

            BigDecimal shippingFee = delivery.getFee() != null ? delivery.getFee() : BigDecimal.ZERO;
            BigDecimal discount = BigDecimal.ZERO;
            Voucher appliedVoucher = null;

            // Áp dụng chiết khấu theo hạng người dùng (UserLevel)
            if (user.getLevel() != null && user.getLevel().getDiscountPercent() > 0) {
                BigDecimal levelDiscount = subtotal
                        .multiply(BigDecimal.valueOf(user.getLevel().getDiscountPercent()))
                        .divide(BigDecimal.valueOf(100), 0, RoundingMode.FLOOR);
                discount = discount.add(levelDiscount);
            }

            // Áp dụng mã giảm giá nếu có
            if (!voucherUsed && form.getVoucherCode() != null && !form.getVoucherCode().isBlank()) {
                Optional<Voucher> vOpt = validateVoucher(form.getVoucherCode().trim(), subtotal, store.getId());
                if (vOpt.isPresent()) {
                    appliedVoucher = vOpt.get();
                    discount = discount.add(calculateDiscount(appliedVoucher, subtotal, shippingFee));
                    appliedVoucher.setUsed(appliedVoucher.getUsed() + 1);
                    voucherRepository.save(appliedVoucher);
                    voucherUsed = true;
                }
            }

            BigDecimal total = subtotal.add(shippingFee).subtract(discount);
            if (total.compareTo(BigDecimal.ZERO) < 0) {
                total = BigDecimal.ZERO;
            }

            Order order = new Order();
            order.setUser(user);
            order.setStore(store);
            order.setDelivery(delivery);
            order.setVoucher(appliedVoucher);
            order.setStatus(OrderStatus.NEW);
            order.setRecipientName(address.getRecipientName());
            order.setRecipientPhone(address.getPhone());
            order.setShippingAddress(fullAddress);
            order.setSubtotal(subtotal);
            order.setDiscount(discount);
            order.setShippingFee(shippingFee);
            order.setTotal(total);
            order.setPaymentMethod(form.getPaymentMethod());
            order.setPaymentStatus(PaymentStatus.UNPAID);
            order.setVnpTxnRef(sharedTxnRef);
            order.setCreatedAt(LocalDateTime.now());
            order.setUpdatedAt(LocalDateTime.now());

            for (CartItem ci : storeItems) {
                Product p = ci.getProduct();
                OrderItem oi = new OrderItem();
                oi.setOrder(order);
                oi.setProduct(p);
                oi.setStyleValue(ci.getStyleValue());
                oi.setQuantity(ci.getQuantity());
                oi.setPrice(p.getCurrentPrice());
                order.getItems().add(oi);

                // Trừ tồn kho an toàn ngay trong @Transactional
                p.setStock(p.getStock() - ci.getQuantity());
                p.setSoldCount(p.getSoldCount() + ci.getQuantity());
                productRepository.save(p);
            }

            orderRepository.save(order);
            createdOrders.add(order);
        }

        // Xóa các sản phẩm đã đặt khỏi giỏ hàng
        cartItemRepository.deleteAll(selected);
        return createdOrders;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Order> getUserOrders(Long userId, OrderStatus status) {
        if (status == null) {
            return orderRepository.findByUserIdOrderByCreatedAtDesc(userId);
        }
        return orderRepository.findByUserIdAndStatusOrderByCreatedAtDesc(userId, status);
    }

    @Override
    @Transactional(readOnly = true)
    public Order getUserOrderDetail(Long userId, Long orderId) {
        return orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
    }

    @Override
    @Transactional
    public void cancelOrder(Long userId, Long orderId) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        if (order.getStatus() != OrderStatus.NEW && order.getStatus() != OrderStatus.CONFIRMED) {
            throw new BusinessException("Chỉ có thể hủy đơn khi chưa giao cho đơn vị vận chuyển");
        }
        order.setStatus(OrderStatus.CANCELLED);
        if (order.getPaymentStatus() == PaymentStatus.PAID) {
            order.setPaymentStatus(PaymentStatus.REFUNDED);
        }
        order.setUpdatedAt(LocalDateTime.now());
        // Hoàn lại tồn kho
        for (OrderItem oi : order.getItems()) {
            Product p = oi.getProduct();
            p.setStock(p.getStock() + oi.getQuantity());
            p.setSoldCount(Math.max(0, p.getSoldCount() - oi.getQuantity()));
            productRepository.save(p);
        }
        orderRepository.save(order);
    }

    @Override
    @Transactional
    public void requestReturn(Long userId, Long orderId, String reason) {
        Order order = orderRepository.findByIdAndUserId(orderId, userId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        if (order.getStatus() != OrderStatus.DELIVERED) {
            throw new BusinessException("Chỉ có thể yêu cầu trả hàng với đơn đã giao thành công");
        }
        order.setStatus(OrderStatus.RETURN_REFUND);
        order.setUpdatedAt(LocalDateTime.now());
        orderRepository.save(order);
    }

    @Override
    @Transactional
    public void confirmVnpayPayment(String vnpTxnRef, boolean success) {
        List<Order> orders = orderRepository.findByVnpTxnRef(vnpTxnRef);
        if (orders.isEmpty()) {
            throw new NotFoundException("Không tìm thấy giao dịch VNPay: " + vnpTxnRef);
        }
        for (Order order : orders) {
            if (success) {
                order.setPaymentStatus(PaymentStatus.PAID);
                order.setUpdatedAt(LocalDateTime.now());
                orderRepository.save(order);

                Transaction tx = new Transaction();
                tx.setStore(order.getStore());
                tx.setOrder(order);
                tx.setAmount(order.getTotal());
                tx.setType("PAYMENT");
                tx.setStatus("SUCCESS");
                tx.setNote("Thanh toán VNPay thành công (" + vnpTxnRef + ")");
                transactionRepository.save(tx);
            } else {
                // Nếu thanh toán thất bại, giữ trạng thái UNPAID để người dùng có thể thanh toán lại hoặc hủy
                order.setUpdatedAt(LocalDateTime.now());
                orderRepository.save(order);
            }
        }
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Voucher> validateVoucher(String code, BigDecimal subtotal, Long storeId) {
        if (code == null || code.isBlank()) return Optional.empty();
        Optional<Voucher> vOpt = voucherRepository.findByCodeIgnoreCase(code.trim());
        if (vOpt.isEmpty()) return Optional.empty();
        Voucher v = vOpt.get();
        if (!v.isActive() || v.getUsed() >= v.getQuantity()) return Optional.empty();
        LocalDateTime now = LocalDateTime.now();
        if (v.getStartAt() != null && now.isBefore(v.getStartAt())) return Optional.empty();
        if (v.getEndAt() != null && now.isAfter(v.getEndAt())) return Optional.empty();
        if (v.getMinOrder() != null && subtotal.compareTo(v.getMinOrder()) < 0) return Optional.empty();
        if (v.getScope() == VoucherScope.SHOP && v.getStore() != null
                && !v.getStore().getId().equals(storeId)) {
            return Optional.empty();
        }
        return Optional.of(v);
    }

    @Override
    public BigDecimal calculateDiscount(Voucher voucher, BigDecimal subtotal, BigDecimal shippingFee) {
        if (voucher == null) return BigDecimal.ZERO;
        BigDecimal discount;
        if (voucher.getDiscountType() == DiscountType.PERCENT) {
            discount = subtotal.multiply(voucher.getDiscountValue())
                    .divide(BigDecimal.valueOf(100), 0, RoundingMode.FLOOR);
        } else if (voucher.getDiscountType() == DiscountType.FREESHIP) {
            discount = shippingFee.min(voucher.getDiscountValue());
        } else {
            discount = voucher.getDiscountValue();
        }
        if (voucher.getMaxDiscount() != null && discount.compareTo(voucher.getMaxDiscount()) > 0) {
            discount = voucher.getMaxDiscount();
        }
        return discount.min(subtotal.add(shippingFee));
    }
}
