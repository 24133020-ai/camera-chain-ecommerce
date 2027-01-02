package com.camerachain.service.impl;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.dto.CheckoutQuote;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.FileStorageService;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.checkout.OrderChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class OrderServiceImpl implements OrderService {
    private static final String PAYMENT_ATTEMPT = "VNPAY_ATTEMPT";
    private static final List<String> CAPTURE_TYPES = List.of("PAYMENT", "PAYMENT_DUPLICATE");

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final OrderRepository orderRepository;
    private final ProductRepository productRepository;
    private final UserAddressRepository addressRepository;
    private final DeliveryRepository deliveryRepository;
    private final VoucherRepository voucherRepository;
    private final TransactionRepository transactionRepository;

    private final StoreRepository storeRepository;
    private final FileStorageService files;
    private final ApplicationEventPublisher events;

    public OrderServiceImpl(CartRepository cartRepository,
                            CartItemRepository cartItemRepository,
                            OrderRepository orderRepository,
                            ProductRepository productRepository,
                            UserAddressRepository addressRepository,
                            DeliveryRepository deliveryRepository,
                            VoucherRepository voucherRepository,
                            TransactionRepository transactionRepository,
                            StoreRepository storeRepository, FileStorageService files,
                            ApplicationEventPublisher events) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.orderRepository = orderRepository;
        this.productRepository = productRepository;
        this.addressRepository = addressRepository;
        this.deliveryRepository = deliveryRepository;
        this.voucherRepository = voucherRepository;
        this.transactionRepository = transactionRepository;
        this.storeRepository = storeRepository;
        this.files = files;
        this.events = events;
    }

    @Override
    @Transactional
    public List<Order> placeOrders(Long userId, CheckoutForm form) {
        if (form.getPaymentMethod() != PaymentMethod.COD && form.getPaymentMethod() != PaymentMethod.VNPAY) {
            throw new BusinessException("Phương thức thanh toán không được hỗ trợ");
        }
        Cart cart = cartRepository.lockByUserId(userId)
                .orElseThrow(() -> new BusinessException("Giỏ hàng của bạn đang trống"));
        Checkout checkout = prepareCheckout(userId, cart, form);
        if (form.getPaymentMethod() == PaymentMethod.VNPAY && checkout.groups().stream()
                .map(group -> group.subtotal().add(group.shipping()).subtract(group.discount()))
                .reduce(BigDecimal.ZERO, BigDecimal::add).signum() == 0) {
            throw new BusinessException("Chọn COD cho đơn hàng có tổng thanh toán bằng 0");
        }
        Map<Long, Integer> quantities = new TreeMap<>();
        for (CartItem item : checkout.items()) {
            quantities.merge(item.getProduct().getId(), item.getQuantity(), Math::addExact);
        }
        quantities.forEach((productId, quantity) -> {
            if (productRepository.reserveStock(productId, quantity) != 1) {
                throw new BusinessException("Tồn kho vừa thay đổi. Vui lòng kiểm tra lại giỏ hàng");
            }
        });

        String reference = form.getPaymentMethod() == PaymentMethod.VNPAY ? paymentReference() : null;
        List<Order> orders = new ArrayList<>();
        for (StoreQuote group : checkout.groups()) {
            if (group.voucher() != null && voucherRepository.redeem(group.voucher().getId()) != 1) {
                throw new BusinessException("Mã giảm giá đã hết lượt sử dụng");
            }
            Order order = createOrder(checkout, group, form.getPaymentMethod(), reference);
            orderRepository.save(order);
            if (reference != null) record(order, PAYMENT_ATTEMPT, order.getTotal(), "PENDING", reference);
            orders.add(order);
            if (order.getPaymentMethod() == PaymentMethod.COD) publish(order, true);
        }
        cartItemRepository.deleteAll(checkout.items());
        return orders;
    }

    @Override
    @Transactional(readOnly = true)
    public CheckoutQuote quote(Long userId, CheckoutForm form) {
        Cart cart = cartRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("Giỏ hàng của bạn đang trống"));
        List<StoreQuote> groups = prepareCheckout(userId, cart, form).groups();
        BigDecimal subtotal = groups.stream().map(StoreQuote::subtotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal shipping = groups.stream().map(StoreQuote::shipping).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal discount = groups.stream().map(StoreQuote::discount).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new CheckoutQuote(subtotal, shipping, discount, subtotal.add(shipping).subtract(discount));
    }

    private Checkout prepareCheckout(Long userId, Cart cart, CheckoutForm form) {
        List<CartItem> items = cartItemRepository.findByCartIdAndSelectedTrue(cart.getId());
        if (items.isEmpty()) throw new BusinessException("Vui lòng chọn ít nhất một sản phẩm để đặt hàng");
        User user = cart.getUser();
        UserAddress address = Optional.ofNullable(form.getAddressId()).flatMap(addressRepository::findById)
                .filter(a -> a.getUser().getId().equals(userId))
                .orElseThrow(() -> new BusinessException("Địa chỉ nhận hàng không hợp lệ"));
        Delivery delivery = Optional.ofNullable(form.getDeliveryId()).flatMap(deliveryRepository::findById)
                .filter(d -> d.isActive() && !d.isDeleted())
                .orElseThrow(() -> new BusinessException("Đơn vị vận chuyển không hợp lệ"));
        Map<Long, List<CartItem>> byStore = new TreeMap<>();
        for (CartItem item : items) {
            Product product = item.getProduct();
            Store store = product.getStore();
            if (item.getQuantity() < 1 || !product.isActive() || product.getStatus() != ProductStatus.APPROVED
                    || !store.isOpen() || store.getStatus() != StoreStatus.APPROVED) {
                throw new BusinessException("Sản phẩm " + product.getName() + " hiện không thể mua");
            }
            StyleValue style = item.getStyleValue();
            if (style != null && (style.isDeleted() || style.getStyle().isDeleted()
                    || !product.getStyleValues().contains(style))) {
                throw new BusinessException("Phiên bản của " + product.getName() + " không còn hợp lệ");
            }
            byStore.computeIfAbsent(store.getId(), key -> new ArrayList<>()).add(item);
        }
        boolean hasCode = form.getVoucherCode() != null && !form.getVoucherCode().isBlank();
        boolean applied = false;
        List<StoreQuote> groups = new ArrayList<>();
        BigDecimal shipping = Objects.requireNonNullElse(delivery.getFee(), BigDecimal.ZERO);
        for (var entry : byStore.entrySet()) {
            List<CartItem> group = entry.getValue();
            BigDecimal subtotal = group.stream()
                    .map(item -> item.getProduct().getCurrentPrice().multiply(BigDecimal.valueOf(item.getQuantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            int memberRate = user.getLevel() == null ? 0 : user.getLevel().getDiscountPercent();
            BigDecimal discount = percentOf(subtotal, BigDecimal.valueOf(memberRate));
            Voucher voucher = hasCode && !applied
                    ? validateVoucher(form.getVoucherCode(), subtotal, entry.getKey()).orElse(null) : null;
            if (voucher != null) {
                applied = true;
                discount = discount.add(calculateDiscount(voucher, subtotal, shipping));
            }
            groups.add(new StoreQuote(group, group.get(0).getProduct().getStore(), voucher, subtotal,
                    shipping, discount.min(subtotal.add(shipping))));
        }
        if (hasCode && !applied) throw new BusinessException("Mã giảm giá không áp dụng được cho giỏ hàng");
        return new Checkout(user, address, delivery, items, groups);
    }

    private Order createOrder(Checkout checkout, StoreQuote group, PaymentMethod method, String reference) {
        Order order = new Order();
        order.setUser(checkout.user());
        order.setStore(group.store());
        order.setDelivery(checkout.delivery());
        order.setVoucher(group.voucher());
        order.setRecipientName(checkout.address().getRecipientName());
        order.setRecipientPhone(checkout.address().getPhone());
        order.setShippingAddress(checkout.address().getFullAddress());
        order.setSubtotal(group.subtotal());
        order.setDiscount(group.discount());
        order.setShippingFee(group.shipping());
        order.setTotal(group.subtotal().add(group.shipping()).subtract(group.discount()));
        order.setPaymentMethod(method);
        order.setVnpTxnRef(reference);
        for (CartItem item : group.items()) {
            OrderItem line = new OrderItem();
            line.setOrder(order);
            line.setProduct(item.getProduct());
            line.setStyleValue(item.getStyleValue());
            line.setQuantity(item.getQuantity());
            line.setPrice(item.getProduct().getCurrentPrice());
            order.getItems().add(line);
        }
        return order;
    }

    private record Checkout(User user, UserAddress address, Delivery delivery, List<CartItem> items,
                            List<StoreQuote> groups) { }

    private record StoreQuote(List<CartItem> items, Store store, Voucher voucher, BigDecimal subtotal,
                              BigDecimal shipping, BigDecimal discount) { }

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
        Order order = requireBuyer(lockOrder(orderId), userId);
        if (order.getStatus() != OrderStatus.NEW) {
            throw new BusinessException("Chỉ có thể hủy đơn khi chưa xác nhận");
        }
        transition(order, OrderStatus.CANCELLED, null);
    }

    @Override
    @Transactional
    public void changeStatus(Long orderId, OrderStatus next, String note) {
        transition(lockOrder(orderId), next, note);
    }

    private void transition(Order order, OrderStatus next, String note) {
        boolean allowed = switch (order.getStatus()) {
            case NEW -> next == OrderStatus.CANCELLED || next == OrderStatus.CONFIRMED;
            case CONFIRMED -> next == OrderStatus.PICKED_UP || next == OrderStatus.CANCELLED;
            case PICKED_UP -> next == OrderStatus.SHIPPING;
            case SHIPPING -> next == OrderStatus.DELIVERED || next == OrderStatus.RETURN_REFUND;
            default -> false;
        };
        if (!allowed) throw new BusinessException("Không thể chuyển trạng thái đơn theo yêu cầu");
        if (next == OrderStatus.CONFIRMED && order.getPaymentMethod() != PaymentMethod.COD
                && order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new BusinessException("Đơn thanh toán online chưa được xác nhận thanh toán");
        }
        if (next == OrderStatus.DELIVERED) {
            order.setPaymentStatus(PaymentStatus.PAID);
            settleSale(order);
        } else if (next == OrderStatus.CANCELLED || next == OrderStatus.RETURN_REFUND) {
            restoreInventory(order);
            if (order.getPaymentStatus() == PaymentStatus.PAID) recordRefund(order);
            order.setReturnReason(cleanNote(note));
            order.setDeliveryFailed(next == OrderStatus.RETURN_REFUND);
        }
        order.setStatus(next);
        order.setUpdatedAt(LocalDateTime.now());
        publish(order, false);
    }

    @Override
    @Transactional
    public void requestReturn(Long userId, Long orderId, String reason, MultipartFile image) {
        Order order = requireBuyer(lockOrder(orderId), userId);
        String normalized = cleanNote(reason);
        if (order.getStatus() != OrderStatus.DELIVERED || order.getPaymentStatus() != PaymentStatus.PAID
                || normalized == null) {
            throw new BusinessException("Chỉ có thể trả đơn đã giao và phải nhập lý do trả hàng");
        }
        order.setReturnReason(normalized);
        order.setReturnImageUrl(image == null || image.isEmpty() ? null : files.upload(image, "returns", false).url());
        order.setDeliveryFailed(false);
        order.setStatus(OrderStatus.RETURN_REFUND);
        order.setUpdatedAt(LocalDateTime.now());
        publish(order, false);
    }

    @Override
    @Transactional
    public void decideReturn(Long orderId, boolean accept) {
        Order order = lockOrder(orderId);
        if (order.getStatus() != OrderStatus.RETURN_REFUND || order.getPaymentStatus() != PaymentStatus.PAID) {
            throw new BusinessException("Đơn hàng không có yêu cầu trả hàng đang chờ xử lý");
        }
        if (accept) {
            restoreInventory(order);
            quantities(order).forEach(productRepository::decrementSold);
            transactionRepository.findFirstByOrderIdAndType(orderId, "SALE").ifPresent(sale -> {
                BigDecimal commission = transactionRepository.findFirstByOrderIdAndType(orderId, "COMMISSION")
                        .map(Transaction::getAmount).orElse(BigDecimal.ZERO);
                BigDecimal credited = sale.getAmount().subtract(commission);
                storeRepository.adjustWallet(order.getStore().getId(), credited.negate());
                record(order, "SALE_REVERSAL", credited, "SUCCESS", "Điều chỉnh số dư khi trả hàng");
            });
            recordRefund(order);
        } else {
            order.setStatus(OrderStatus.DELIVERED);
            order.setDeliveryFailed(false);
        }
        order.setUpdatedAt(LocalDateTime.now());
        publish(order, false);
    }

    @Override
    @Transactional
    public void redeliver(Long orderId) {
        Order order = lockOrder(orderId);
        if (!order.isRedeliverable()) {
            throw new BusinessException("Chỉ giao lại được đơn COD giao thất bại");
        }
        quantities(order).forEach((productId, quantity) -> {
            if (productRepository.reserveStock(productId, quantity) != 1) {
                throw new BusinessException("Không đủ tồn kho để giao lại đơn #" + orderId);
            }
        });
        if (order.getVoucher() != null && voucherRepository.redeem(order.getVoucher().getId()) != 1) {
            throw new BusinessException("Mã giảm giá của đơn #" + orderId + " đã tắt hoặc hết lượt sử dụng");
        }
        order.setStatus(OrderStatus.CONFIRMED);
        order.setReturnReason(null);
        order.setDeliveryFailed(false);
        order.setUpdatedAt(LocalDateTime.now());
        publish(order, false);
    }

    private Map<Long, Integer> quantities(Order order) {
        Map<Long, Integer> quantities = new TreeMap<>();
        for (OrderItem item : order.getItems()) {
            quantities.merge(item.getProduct().getId(), item.getQuantity(), Math::addExact);
        }
        return quantities;
    }

    private void restoreInventory(Order order) {
        quantities(order).forEach(productRepository::restoreStock);
        if (order.getVoucher() != null) voucherRepository.restoreUse(order.getVoucher().getId());
    }

    private void settleSale(Order order) {
        quantities(order).forEach(productRepository::incrementSold);
        Store store = order.getStore();
        BigDecimal revenue = order.getSubtotal().subtract(order.getDiscount()).max(BigDecimal.ZERO);
        Commission policy = store.getCommission();
        BigDecimal rate = policy == null ? BigDecimal.ZERO : Objects.requireNonNullElse(policy.getRatePercent(), BigDecimal.ZERO);
        BigDecimal commission = percentOf(revenue, rate).max(BigDecimal.ZERO).min(revenue);
        storeRepository.adjustWallet(store.getId(), revenue.subtract(commission));
        record(order, "SALE", revenue, "SUCCESS", "Doanh thu đơn đã giao, chưa trừ hoa hồng");
        record(order, "COMMISSION", commission, "SUCCESS", "Hoa hồng đơn đã giao");
    }

    private void recordRefund(Order order) {
        order.setPaymentStatus(PaymentStatus.REFUNDED);
        record(order, "REFUND", order.getTotal(), "PENDING", "Đã ghi nhận hoàn tiền nội bộ, chờ đối soát");
    }

    private void record(Order order, String type, BigDecimal amount, String status, String note) {
        Transaction tx = new Transaction();
        tx.setStore(order.getStore());
        tx.setOrder(order);
        tx.setType(type);
        tx.setAmount(amount);
        tx.setStatus(status);
        tx.setNote(note);
        transactionRepository.save(tx);
    }

    @Override
    @Transactional
    public BigDecimal getPaymentTotal(Long userId, String reference) {
        return paymentGroup(userId, reference).stream().map(Order::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    @Transactional
    public void confirmVnpayPayment(Long userId, String reference, BigDecimal amount) {
        List<Order> orders = paymentGroup(userId, reference);
        BigDecimal expected = orders.stream().map(Order::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add);
        if (amount == null || expected.compareTo(amount) != 0) {
            throw new BusinessException("Số tiền thanh toán không khớp với đơn hàng");
        }
        for (Order order : orders) {
            if (transactionRepository.existsByOrderIdAndTypeInAndNote(order.getId(), CAPTURE_TYPES, reference)) {
                continue;
            }
            if (order.getPaymentStatus() != PaymentStatus.UNPAID) {
                String legacyNote = "Thanh toán VNPay thành công (" + reference + ")";
                if (!transactionRepository.existsByOrderIdAndTypeInAndNote(order.getId(), CAPTURE_TYPES, legacyNote)) {
                    record(order, "PAYMENT_DUPLICATE", order.getTotal(), "SUCCESS", reference);
                    record(order, "REFUND", order.getTotal(), "PENDING", "Đối soát lần thanh toán " + reference);
                }
                continue;
            }
            order.setPaymentStatus(PaymentStatus.PAID);
            order.setUpdatedAt(LocalDateTime.now());
            record(order, "PAYMENT", order.getTotal(), "SUCCESS", reference);
            if (order.getStatus() == OrderStatus.CANCELLED || order.getStatus() == OrderStatus.RETURN_REFUND) {
                recordRefund(order);
            } else {
                publish(order, true);
            }
        }
    }

    @Override
    @Transactional
    @org.springframework.scheduling.annotation.Scheduled(fixedDelay = 60_000, initialDelay = 60_000)
    public int expireUnpaidOrders() {
        int expired = 0;
        LocalDateTime cutoff = LocalDateTime.now().minusMinutes(15);
        for (Long id : orderRepository.findOrderIdsBefore(OrderStatus.NEW, PaymentStatus.UNPAID, PaymentMethod.COD, cutoff)) {
            Order order = orderRepository.lockById(id).orElse(null);
            if (order != null && order.getStatus() == OrderStatus.NEW && order.getPaymentStatus() == PaymentStatus.UNPAID
                    && order.getPaymentMethod() != PaymentMethod.COD && order.getCreatedAt() != null
                    && order.getCreatedAt().isBefore(cutoff)) {
                transition(order, OrderStatus.CANCELLED, "Hết hạn thanh toán");
                expired++;
            }
        }
        return expired;
    }

    @Override
    @Transactional
    public void confirmVnpayIpn(String reference, BigDecimal amount) {
        if (reference == null || reference.isBlank() || reference.length() > 100) {
            throw new NotFoundException("Không tìm thấy giao dịch VNPay");
        }
        List<Transaction> attempts = transactionRepository.findByTypeAndNoteOrderByOrderId(PAYMENT_ATTEMPT, reference);
        List<Order> orders = attempts.isEmpty() ? orderRepository.lockByPaymentReference(reference)
                : attempts.stream().map(attempt -> lockOrder(attempt.getOrder().getId())).toList();
        if (orders.isEmpty() || orders.stream().anyMatch(order -> order.getPaymentMethod() != PaymentMethod.VNPAY)) {
            throw new NotFoundException("Không tìm thấy giao dịch VNPay");
        }
        Long ownerId = orders.get(0).getUser().getId();
        confirmVnpayPayment(ownerId, reference, amount);
    }

    @Override
    @Transactional
    public Order retryVnpayPayment(Long userId, Long orderId) {
        String previous = orderRepository.findPaymentReference(orderId, userId).orElse(null);
        Order order = previous == null ? requireBuyer(lockOrder(orderId), userId)
                : paymentGroup(userId, previous).stream().filter(candidate -> candidate.getId().equals(orderId))
                    .findFirst().orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch VNPay"));
        if (order.getPaymentMethod() != PaymentMethod.VNPAY || order.getPaymentStatus() != PaymentStatus.UNPAID
                || order.getStatus() != OrderStatus.NEW) {
            throw new BusinessException("Đơn hàng này không thể thanh toán lại");
        }
        if (previous != null && transactionRepository.findByTypeAndNoteOrderByOrderId(PAYMENT_ATTEMPT, previous).isEmpty()) {
            for (Order original : paymentGroup(userId, previous)) {
                record(original, PAYMENT_ATTEMPT, original.getTotal(), "PENDING", previous);
            }
        }
        String reference = paymentReference();
        order.setVnpTxnRef(reference);
        record(order, PAYMENT_ATTEMPT, order.getTotal(), "PENDING", reference);
        order.setUpdatedAt(LocalDateTime.now());
        return order;
    }

    private List<Order> paymentGroup(Long userId, String reference) {
        if (reference == null || reference.isBlank() || reference.length() > 100) {
            throw new NotFoundException("Không tìm thấy giao dịch VNPay");
        }
        List<Transaction> attempts = transactionRepository.findByTypeAndNoteOrderByOrderId(PAYMENT_ATTEMPT, reference);
        List<Order> orders = attempts.isEmpty() ? orderRepository.lockByPaymentReference(reference)
                : attempts.stream().map(attempt -> lockOrder(attempt.getOrder().getId())).toList();
        if (orders.isEmpty() || orders.stream().anyMatch(order -> order.getPaymentMethod() != PaymentMethod.VNPAY
                || !order.getUser().getId().equals(userId))) {
            throw new NotFoundException("Không tìm thấy giao dịch VNPay");
        }
        return orders;
    }

    private Order lockOrder(Long orderId) {
        return orderRepository.lockById(orderId).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
    }

    private Order requireBuyer(Order order, Long userId) {
        if (!order.getUser().getId().equals(userId)) throw new NotFoundException("Không tìm thấy đơn hàng");
        return order;
    }

    private void publish(Order order, boolean newOrder) {
        events.publishEvent(new OrderChanged(order.getId(), order.getStore().getId(), order.getUser().getId(),
                order.getStore().getOwner().getId(), order.getStatus(), newOrder));
    }

    private String paymentReference() {
        return "CC" + UUID.randomUUID().toString().replace("-", "");
    }

    private BigDecimal percentOf(BigDecimal amount, BigDecimal rate) {
        return amount.multiply(rate).movePointLeft(2).setScale(0, RoundingMode.FLOOR);
    }

    private String cleanNote(String note) {
        if (note == null || note.isBlank()) return null;
        if (note.strip().length() > 500) throw new BusinessException("Lý do tối đa 500 ký tự");
        return note.strip();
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
        if (v.getScope() == VoucherScope.SHOP && (v.getStore() == null
                || !v.getStore().getId().equals(storeId))) {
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
