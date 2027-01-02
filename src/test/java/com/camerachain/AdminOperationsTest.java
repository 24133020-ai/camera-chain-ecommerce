package com.camerachain;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.dto.vendor.VendorForms.Withdrawal;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.security.AppUserDetails;
import com.camerachain.security.CustomUserDetailsService;
import com.camerachain.security.JwtTokenProvider;
import com.camerachain.service.BusinessException;
import com.camerachain.service.admin.AdminManageService;
import com.camerachain.service.cart.CartService;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.realtime.NotifyService;
import com.camerachain.service.shipper.ShipperService;
import com.camerachain.service.vendor.VendorFinanceService;
import com.camerachain.service.vendor.VendorOrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.*;

import static org.assertj.core.api.Assertions.*;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "CAMERA_CHAIN_TEST_DB_PASSWORD", matches = ".+")
class AdminOperationsTest {
    private static final BigDecimal AMOUNT = BigDecimal.valueOf(1000);

    @Autowired MockMvc mvc;
    @Autowired JwtTokenProvider jwt;
    @Autowired CustomUserDetailsService details;
    @Autowired AdminManageService admin;
    @Autowired VendorFinanceService finance;
    @Autowired VendorOrderService vendorOrders;
    @Autowired ShipperService shippers;
    @Autowired OrderService checkout;
    @Autowired CartService cart;
    @Autowired NotifyService notifications;
    @Autowired UserRepository users;
    @Autowired RoleRepository roles;
    @Autowired StoreRepository stores;
    @Autowired ProductRepository products;
    @Autowired OrderRepository orders;
    @Autowired VoucherRepository vouchers;
    @Autowired TransactionRepository transactions;
    @Autowired ShipperAssignmentRepository assignments;
    @Autowired UserAddressRepository addresses;
    @Autowired DeliveryRepository deliveries;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void approvingAndRejectingTogetherProcessesTheWithdrawalOnce() throws Exception {
        for (int round = 0; round < 5; round++) {
            Long request = withdrawal();
            BigDecimal held = wallet();
            assertThat(race(() -> admin.approveWithdrawal(request), () -> admin.rejectWithdrawal(request, "Sai tài khoản")))
                    .isEqualTo(1);
            boolean rejected = transactions.findById(request).orElseThrow().getStatus().equals("REJECTED");
            assertThat(wallet()).isEqualByComparingTo(rejected ? held.add(AMOUNT) : held);
        }
    }

    @Test
    void rejectingReturnsTheHeldMoneyOnceAndTellsTheShop() {
        Long request = withdrawal();
        BigDecimal held = wallet();
        assertThatThrownBy(() -> admin.rejectWithdrawal(request, " ")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> admin.rejectWithdrawal(request, "x".repeat(201))).isInstanceOf(BusinessException.class);
        assertThat(wallet()).isEqualByComparingTo(held);

        admin.rejectWithdrawal(request, "x".repeat(200));
        assertThatThrownBy(() -> admin.rejectWithdrawal(request, "Lần hai")).isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> admin.approveWithdrawal(request)).isInstanceOf(BusinessException.class);
        assertThat(wallet()).isEqualByComparingTo(held.add(AMOUNT));
        assertThat(transactions.findById(request).orElseThrow().getNote()).contains("Từ chối: x");
        assertThat(notifications.list(shop().getOwner().getId()).items())
                .anyMatch(item -> item.content().contains("#" + request + " bị từ chối")
                        && item.link().equals("/vendor/wallet?storeId=" + shop().getId()));
    }

    @Test
    void rejectingKeepsMoneyCreditedAtTheSameTime() {
        Long request = withdrawal();
        BigDecimal held = wallet();
        TransactionTemplate rejection = new TransactionTemplate(transactionManager);
        TransactionTemplate credit = new TransactionTemplate(transactionManager);
        credit.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        rejection.executeWithoutResult(outer -> {
            stores.findById(shop().getId()).orElseThrow();
            credit.executeWithoutResult(inner -> stores.adjustWallet(shop().getId(), BigDecimal.TEN));
            admin.rejectWithdrawal(request, "Sai tài khoản");
        });
        assertThat(wallet()).isEqualByComparingTo(held.add(AMOUNT).add(BigDecimal.TEN));
    }

    @Test
    void redeliveryReservesStockAgainAndPaysTheShopOnce() {
        Product product = stocked(20);
        Long order = confirmedOrder(product, null);
        Long first = shipper("first-attempt");
        Long second = shipper("second-attempt");
        assertThat(stock(product)).isEqualTo(19);
        admin.assignOrderToShipper(manager(), order, first, null);
        Long failed = latest(order).getId();
        deliver(failed, first, OrderStatus.RETURN_REFUND);
        assertThat(stock(product)).isEqualTo(20);
        Order legacyOrder = orders.findById(order).orElseThrow();
        legacyOrder.setDeliveryFailed(false);
        orders.saveAndFlush(legacyOrder);

        admin.assignOrderToShipper(manager(), order, second, null);
        assertThat(stock(product)).isEqualTo(19);
        assertThat(latest(order).getId()).isNotEqualTo(failed);
        assertThat(notifications.list(second).items()).anyMatch(item -> item.content().contains("#" + order));
        assertThatThrownBy(() -> shippers.updateDeliveryStatus(failed, first, OrderStatus.PICKED_UP, null))
                .isInstanceOf(BusinessException.class);

        BigDecimal before = wallet();
        deliver(latest(order).getId(), second, OrderStatus.DELIVERED);
        assertThat(stock(product)).isEqualTo(19);
        assertThat(wallet()).isGreaterThan(before);
        assertThat(sales(order)).isEqualTo(1);
    }

    @Test
    void redeliveryWithoutStockOrVoucherChangesNothing() {
        Product product = stocked(5);
        Voucher voucher = new Voucher();
        voucher.setCode("REDELIVER-TEST");
        voucher.setScope(VoucherScope.PLATFORM);
        voucher.setDiscountType(DiscountType.AMOUNT);
        voucher.setDiscountValue(BigDecimal.ONE);
        voucher.setQuantity(1);
        vouchers.saveAndFlush(voucher);
        Long order = confirmedOrder(product, voucher.getCode());
        Long courier = shipper("voucher-attempt");
        admin.assignOrderToShipper(manager(), order, courier, null);
        Long failed = latest(order).getId();
        deliver(failed, courier, OrderStatus.RETURN_REFUND);

        setStock(product, 0);
        assertThatThrownBy(() -> admin.assignOrderToShipper(manager(), order, courier, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("tồn kho");
        assertUnchanged(order, failed, product, 0, voucher, 0);

        setStock(product, 5);
        voucher.setUsed(1);
        vouchers.saveAndFlush(voucher);
        assertThatThrownBy(() -> admin.assignOrderToShipper(manager(), order, courier, null))
                .isInstanceOf(BusinessException.class).hasMessageContaining("Mã giảm giá");
        assertUnchanged(order, failed, product, 5, voucher, 1);
    }

    @Test
    void vendorAndManagerShareOneAssignment() throws Exception {
        Long owner = shop().getOwner().getId();
        Long one = shipper("vendor-choice");
        Long two = shipper("manager-choice");
        for (int round = 0; round < 5; round++) {
            Long order = confirmedOrder(stocked(20), null);
            assertThat(race(() -> vendorOrders.assign(owner, shop().getId(), order, one),
                    () -> admin.assignOrderToShipper(manager(), order, two, null))).isZero();
            assertThat(assignments.findAll().stream().filter(a -> a.getOrder().getId().equals(order))).hasSize(1);
        }
    }

    @Test
    void confirmingDeliveryTwiceTogetherPaysTheShopOnce() throws Exception {
        Long courier = shipper("double-click");
        for (int round = 0; round < 5; round++) {
            Long order = confirmedOrder(stocked(20), null);
            admin.assignOrderToShipper(manager(), order, courier, null);
            Long assignment = latest(order).getId();
            shippers.updateDeliveryStatus(assignment, courier, OrderStatus.PICKED_UP, null);
            shippers.updateDeliveryStatus(assignment, courier, OrderStatus.SHIPPING, null);
            Runnable done = () -> shippers.updateDeliveryStatus(assignment, courier, OrderStatus.DELIVERED, null);
            assertThat(race(done, done)).isEqualTo(1);
            assertThat(sales(order)).isEqualTo(1);
        }
    }

    @Test
    void adminAssignsAManagerToANewShop() throws Exception {
        Store created = new Store();
        created.setName("Shop chưa có Manager");
        created.setOwner(shop().getOwner());
        created.setStatus(StoreStatus.APPROVED);
        Long store = stores.saveAndFlush(created).getId();
        Long other = account("other-manager", RoleName.MANAGER);
        assertThat(managedStores(other)).doesNotContain(store);

        mvc.perform(get("/admin/stores").header("Authorization", token("admin")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Chưa gán")));
        mvc.perform(post("/admin/stores/{id}/manager", store).param("managerId", other.toString())
                .header("Authorization", token("vendor1"))).andExpect(status().isForbidden());
        mvc.perform(post("/admin/stores/{id}/manager", store).param("managerId", shop().getOwner().getId().toString())
                .header("Authorization", token("admin"))).andExpect(flash().attributeExists("error"));
        mvc.perform(post("/admin/stores/{id}/manager", store).param("managerId", other.toString())
                .header("Authorization", token("admin"))).andExpect(flash().attributeExists("success"));
        assertThat(managedStores(other)).contains(store);
        assertThat(managedStores(manager())).doesNotContain(store);
    }

    @Test
    void dashboardShowsWhoIsAskingForMoneyAndKeepsTheFilter() throws Exception {
        Long request = withdrawal();
        mvc.perform(get("/admin").param("txType", "WITHDRAW").param("txStatus", "PENDING").param("period", "year")
                        .header("Authorization", token("admin")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/admin/transactions/" + request + "/reject")))
                .andExpect(content().string(containsString("Ngân hàng thử 0001")))
                .andExpect(content().string(containsString("name=\"period\" value=\"year\"")))
                .andExpect(content().string(containsString("name=\"reason\"")));
    }

    @Test
    void buyerReturnCannotBeRedeliveredAndRefundIsReconciledOnce() {
        Product product = stocked(10);
        Long order = confirmedOrder(product, null);
        Long courier = shipper("return-courier");
        admin.assignOrderToShipper(manager(), order, courier, null);
        deliver(latest(order).getId(), courier, OrderStatus.DELIVERED);
        checkout.requestReturn(user("user"), order, "Máy bị lỗi", null);
        assertThatThrownBy(() -> admin.assignOrderToShipper(manager(), order, courier, null))
                .isInstanceOf(BusinessException.class);
        assertThatThrownBy(() -> checkout.redeliver(order)).isInstanceOf(BusinessException.class);

        checkout.decideReturn(order, true);
        Long refund = transactions.findAll().stream()
                .filter(t -> t.getOrder() != null && t.getOrder().getId().equals(order) && "REFUND".equals(t.getType()))
                .findFirst().orElseThrow().getId();
        admin.confirmRefund(refund);
        assertThat(transactions.findById(refund).orElseThrow().getStatus()).isEqualTo("SUCCESS");
        assertThatThrownBy(() -> admin.confirmRefund(refund)).isInstanceOf(BusinessException.class);
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void lastAdminRoleIsProtectedAndStatusChangesNotifyTheShop() {
        User adminUser = users.findByEmailIgnoreCase("admin@camera.test").orElseThrow();
        Role userRole = roles.findByName(RoleName.USER).orElseThrow();
        if (users.findAll().stream().filter(u -> u.getRole().getName() == RoleName.ADMIN).count() == 1) {
            assertThatThrownBy(() -> admin.updateUserRole(null, adminUser.getId(), userRole.getId()))
                    .isInstanceOf(BusinessException.class)
                    .hasMessageContaining("Quản trị viên cuối cùng");
        }
        Product product = stocked(5);
        admin.updateProductStatus(product.getId(), ProductStatus.BANNED);
        assertThat(notifications.list(shop().getOwner().getId()).items())
                .anyMatch(item -> item.content().contains(product.getName()));
        Store store = shop();
        admin.updateStoreStatus(store.getId(), StoreStatus.APPROVED);
        assertThat(notifications.list(store.getOwner().getId()).items())
                .anyMatch(item -> item.content().contains(store.getName()));
    }

    private void assertUnchanged(Long order, Long assignment, Product product, int stock, Voucher voucher, int used) {
        assertThat(orders.findById(order).orElseThrow().getStatus()).isEqualTo(OrderStatus.RETURN_REFUND);
        assertThat(latest(order).getId()).isEqualTo(assignment);
        assertThat(stock(product)).isEqualTo(stock);
        assertThat(vouchers.findById(voucher.getId()).orElseThrow().getUsed()).isEqualTo(used);
    }

    /** Chạy hai thao tác cùng lúc, trả về số thao tác bị từ chối vì nghiệp vụ. */
    private int race(Runnable first, Runnable second) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(2);
        CyclicBarrier start = new CyclicBarrier(2);
        try {
            List<Future<Integer>> results = List.of(first, second).stream().map(action -> executor.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                try {
                    action.run();
                    return 0;
                } catch (BusinessException ex) {
                    return 1;
                }
            })).toList();
            return results.get(0).get(20, TimeUnit.SECONDS) + results.get(1).get(20, TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
    }

    private Long withdrawal() {
        stores.findById(shop().getId()).ifPresent(store -> {
            store.setWallet(BigDecimal.valueOf(50_000));
            stores.saveAndFlush(store);
        });
        finance.withdraw(shop().getOwner().getId(), shop().getId(), new Withdrawal(AMOUNT, "Ngân hàng thử 0001"));
        return transactions.findWalletEntries(shop().getId(), PageRequest.of(0, 1)).getContent().get(0).getId();
    }

    private Long confirmedOrder(Product product, String voucher) {
        Long buyer = user("user");
        cart.addItem(buyer, product.getId(), null, 1);
        CheckoutForm form = new CheckoutForm();
        form.setAddressId(addresses.findByUserIdOrderByDefaultAddressDescIdAsc(buyer).get(0).getId());
        form.setDeliveryId(deliveries.findByActiveTrueAndDeletedFalse().get(0).getId());
        form.setPaymentMethod(PaymentMethod.COD);
        form.setVoucherCode(voucher);
        Long order = checkout.placeOrders(buyer, form).get(0).getId();
        checkout.changeStatus(order, OrderStatus.CONFIRMED, null);
        return order;
    }

    private void deliver(Long assignment, Long courier, OrderStatus result) {
        for (OrderStatus next : List.of(OrderStatus.PICKED_UP, OrderStatus.SHIPPING, result)) {
            shippers.updateDeliveryStatus(assignment, courier, next, null);
        }
    }

    private Product stocked(int stock) {
        Product product = products.findByStoreIdOrderByIdDesc(shop().getId(), PageRequest.of(0, 50)).stream()
                .filter(item -> item.isActive() && item.getStatus() == ProductStatus.APPROVED).findFirst().orElseThrow();
        return setStock(product, stock);
    }

    private Product setStock(Product product, int stock) {
        Product current = products.findById(product.getId()).orElseThrow();
        current.setStock(stock);
        return products.saveAndFlush(current);
    }

    private int stock(Product product) {
        return products.findById(product.getId()).orElseThrow().getStock();
    }

    private long sales(Long order) {
        return transactions.findAll().stream().filter(tx -> tx.getType().equals("SALE")
                && tx.getOrder() != null && tx.getOrder().getId().equals(order)).count();
    }

    private ShipperAssignment latest(Long order) {
        return assignments.findFirstByOrderIdOrderByIdDesc(order).orElseThrow();
    }

    private List<Long> managedStores(Long manager) {
        return admin.listStoresForManager(manager).stream().map(Store::getId).toList();
    }

    private BigDecimal wallet() {
        return shop().getWallet();
    }

    private Store shop() {
        return stores.findByOwnerIdOrderById(user("vendor1")).get(0);
    }

    private Long manager() {
        return user("manager");
    }

    private Long shipper(String name) {
        return account(name, RoleName.SHIPPER);
    }

    private Long account(String name, RoleName role) {
        User account = new User();
        account.setEmail(name + "@camera.test");
        account.setFullName(name);
        account.setPassword("không dùng để đăng nhập");
        account.setRole(roles.findByName(role).orElseThrow());
        account.setEnabled(true);
        return users.saveAndFlush(account).getId();
    }

    private Long user(String name) {
        return users.findByEmailIgnoreCase(name + "@camera.test").orElseThrow().getId();
    }

    private String token(String name) {
        return "Bearer " + jwt.createToken((AppUserDetails) details.loadUserByUsername(name + "@camera.test"));
    }
}
