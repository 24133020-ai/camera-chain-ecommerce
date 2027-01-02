package com.camerachain;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.cart.CartService;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.checkout.VnpayService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "CAMERA_CHAIN_TEST_DB_PASSWORD", matches = ".+")
class CheckoutIntegrationTest {
    @Autowired OrderService checkout;
    @Autowired CartService cart;
    @Autowired UserRepository users;
    @Autowired UserAddressRepository addresses;
    @Autowired DeliveryRepository deliveries;
    @Autowired ProductRepository products;
    @Autowired StoreRepository stores;
    @Autowired VoucherRepository vouchers;
    @Autowired TransactionRepository transactions;
    @Autowired OrderRepository orders;
    @Autowired VnpayService vnpay;

    @Test
    void onlyOneBuyerCanReserveTheLastItem() throws Exception {
        Product product = availableProducts().get(0);
        int previousStock = product.getStock();
        product.setStock(1);
        products.saveAndFlush(product);
        Long first = buyer("user");
        Long second = buyer("user2");
        cart.addItem(first, product.getId(), null, 1);
        cart.addItem(second, product.getId(), null, 1);
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<Order> a = executor.submit(reservation(start, first));
            Future<Order> b = executor.submit(reservation(start, second));
            start.countDown();
            Order one = a.get(15, TimeUnit.SECONDS);
            Order two = b.get(15, TimeUnit.SECONDS);
            assertThat(List.of(one == null, two == null)).containsExactlyInAnyOrder(false, true);
            assertThat(products.findById(product.getId()).orElseThrow().getStock()).isZero();
            Order winner = one == null ? two : one;
            checkout.cancelOrder(one == null ? second : first, winner.getId());
            assertThat(products.findById(product.getId()).orElseThrow().getStock()).isEqualTo(1);
        } finally {
            executor.shutdownNow();
            Product current = products.findById(product.getId()).orElseThrow();
            current.setStock(previousStock);
            products.saveAndFlush(current);
            clearCart(first);
            clearCart(second);
        }
    }

    @Test
    void quoteMatchesSeveralShopsAndPaymentIsScopedAndIdempotent() {
        Long buyer = buyer("user");
        Product first = availableProducts().get(0);
        Product second = availableProducts().stream()
                .filter(product -> !product.getStore().getId().equals(first.getStore().getId()))
                .findFirst().orElseThrow();
        cart.addItem(buyer, first.getId(), null, 1);
        cart.addItem(buyer, second.getId(), null, 1);
        CheckoutForm form = form(buyer, PaymentMethod.VNPAY);
        var quote = checkout.quote(buyer, form);
        List<Order> orders = checkout.placeOrders(buyer, form);
        assertThat(orders).hasSize(2);
        assertThat(orders.stream().map(Order::getTotal).reduce(BigDecimal.ZERO, BigDecimal::add))
                .isEqualByComparingTo(quote.total());
        String reference = orders.get(0).getVnpTxnRef();
        assertThatThrownBy(() -> checkout.getPaymentTotal(buyer("user2"), reference)).isInstanceOf(NotFoundException.class);
        assertThatThrownBy(() -> checkout.confirmVnpayPayment(buyer, reference, quote.total().add(BigDecimal.ONE)))
                .isInstanceOf(BusinessException.class);
        assertThat(checkout.getUserOrderDetail(buyer, orders.get(0).getId()).getPaymentStatus())
                .isEqualTo(PaymentStatus.UNPAID);

        Order retried = checkout.retryVnpayPayment(buyer, orders.get(0).getId());
        assertThat(retried.getVnpTxnRef()).isNotEqualTo(reference);
        long before = transactions.count();
        checkout.confirmVnpayPayment(buyer, retried.getVnpTxnRef(), retried.getTotal());
        checkout.confirmVnpayPayment(buyer, retried.getVnpTxnRef(), retried.getTotal());
        assertThat(transactions.count()).isEqualTo(before + 1);
        assertThat(checkout.getUserOrderDetail(buyer, orders.get(1).getId()).getPaymentStatus())
                .isEqualTo(PaymentStatus.UNPAID);
        checkout.confirmVnpayPayment(buyer, reference, quote.total());
        checkout.confirmVnpayPayment(buyer, reference, quote.total());
        assertThat(checkout.getUserOrderDetail(buyer, orders.get(1).getId()).getPaymentStatus())
                .isEqualTo(PaymentStatus.PAID);
        assertThat(transactions.count()).isEqualTo(before + 4);
        assertThat(transactions.findFirstByOrderIdAndType(retried.getId(), "REFUND")).isPresent();
        assertThat(vnpay.verifySignature(Map.of())).isFalse();
    }

    @Test
    void cancelRestoresVoucherAndDeliverySettlesWalletOnlyOnce() {
        Long buyer = buyer("user");
        Product product = availableProducts().get(0);
        Voucher voucher = new Voucher();
        voucher.setCode("CHECKOUT-TEST");
        voucher.setScope(VoucherScope.PLATFORM);
        voucher.setDiscountType(DiscountType.AMOUNT);
        voucher.setDiscountValue(BigDecimal.ONE);
        voucher.setQuantity(1);
        vouchers.saveAndFlush(voucher);
        CheckoutForm form = form(buyer, PaymentMethod.COD);
        form.setVoucherCode(voucher.getCode());
        cart.addItem(buyer, product.getId(), null, 1);
        Order cancelled = checkout.placeOrders(buyer, form).get(0);
        checkout.cancelOrder(buyer, cancelled.getId());
        assertThat(vouchers.findById(voucher.getId()).orElseThrow().getUsed()).isZero();

        cart.addItem(buyer, product.getId(), null, 1);
        Order order = checkout.placeOrders(buyer, form).get(0);
        Long id = order.getId();
        Long store = product.getStore().getId();
        BigDecimal before = stores.findById(store).orElseThrow().getWallet();
        assertThatThrownBy(() -> checkout.changeStatus(id, OrderStatus.DELIVERED, null)).isInstanceOf(BusinessException.class);
        for (OrderStatus state : List.of(OrderStatus.CONFIRMED, OrderStatus.PICKED_UP, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            checkout.changeStatus(id, state, null);
        }
        assertThatThrownBy(() -> checkout.changeStatus(id, OrderStatus.DELIVERED, null)).isInstanceOf(BusinessException.class);
        assertThat(stores.findById(store).orElseThrow().getWallet()).isGreaterThan(before);
        checkout.requestReturn(buyer, id, "Cần đổi sản phẩm", null);
        checkout.decideReturn(id, true);
        assertThat(stores.findById(store).orElseThrow().getWallet()).isEqualByComparingTo(before);
    }

    @Test
    void unpaidOnlineOrderExpiresAndReleasesStock() {
        Long buyer = buyer("user2");
        Product product = availableProducts().get(0);
        int before = product.getStock();
        cart.addItem(buyer, product.getId(), null, 1);
        Order order = checkout.placeOrders(buyer, form(buyer, PaymentMethod.VNPAY)).get(0);
        assertThat(products.findById(product.getId()).orElseThrow().getStock()).isEqualTo(before - 1);
        Order stored = orders.findById(order.getId()).orElseThrow();
        stored.setCreatedAt(java.time.LocalDateTime.now().minusMinutes(16));
        orders.saveAndFlush(stored);
        assertThat(checkout.expireUnpaidOrders()).isGreaterThanOrEqualTo(1);
        assertThat(orders.findById(order.getId()).orElseThrow().getStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(products.findById(product.getId()).orElseThrow().getStock()).isEqualTo(before);
    }

    @Test
    void paymentAndExpirationKeepStockAndPaymentConsistent() throws Exception {
        Long buyer = buyer("user2");
        Product product = availableProducts().get(0);
        int before = product.getStock();
        cart.addItem(buyer, product.getId(), null, 1);
        Order order = checkout.placeOrders(buyer, form(buyer, PaymentMethod.VNPAY)).get(0);
        Order stored = orders.findById(order.getId()).orElseThrow();
        stored.setCreatedAt(java.time.LocalDateTime.now().minusMinutes(16));
        orders.saveAndFlush(stored);

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            CyclicBarrier start = new CyclicBarrier(2);
            Future<Integer> expiry = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return checkout.expireUnpaidOrders();
            });
            Future<Void> payment = executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                checkout.confirmVnpayIpn(order.getVnpTxnRef(), order.getTotal());
                return null;
            });
            expiry.get(10, TimeUnit.SECONDS);
            payment.get(10, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }

        Order result = orders.findById(order.getId()).orElseThrow();
        boolean expired = result.getStatus() == OrderStatus.CANCELLED;
        assertThat(result.getPaymentStatus()).isEqualTo(expired ? PaymentStatus.REFUNDED : PaymentStatus.PAID);
        assertThat(products.findById(product.getId()).orElseThrow().getStock()).isEqualTo(expired ? before : before - 1);
    }

    private Callable<Order> reservation(CountDownLatch start, Long user) {
        return () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                return checkout.placeOrders(user, form(user, PaymentMethod.COD)).get(0);
            } catch (BusinessException ex) {
                assertThat(ex.getMessage()).contains("Tồn kho");
                return null;
            }
        };
    }

    private Long buyer(String name) {
        return users.findByEmailIgnoreCase(name + "@camera.test").orElseThrow().getId();
    }

    private CheckoutForm form(Long buyer, PaymentMethod method) {
        CheckoutForm form = new CheckoutForm();
        form.setAddressId(addresses.findByUserIdOrderByDefaultAddressDescIdAsc(buyer).get(0).getId());
        form.setDeliveryId(deliveries.findByActiveTrueAndDeletedFalse().get(0).getId());
        form.setPaymentMethod(method);
        return form;
    }

    private List<Product> availableProducts() {
        return products.findAll().stream().filter(product -> product.isActive()
                && product.getStatus() == ProductStatus.APPROVED && product.getStock() > 2).toList();
    }

    private void clearCart(Long buyer) {
        cart.getSelectedItems(buyer).forEach(item -> cart.removeItem(buyer, item.getId()));
    }
}
