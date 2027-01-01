package com.camerachain;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.PaymentMethod;
import com.camerachain.entity.ProductStatus;
import com.camerachain.entity.Store;
import com.camerachain.repository.*;
import com.camerachain.security.AppUserDetails;
import com.camerachain.security.JwtTokenProvider;
import com.camerachain.security.CustomUserDetailsService;
import com.camerachain.service.cart.CartService;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.BusinessException;
import com.camerachain.service.vendor.VendorOrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@ActiveProfiles("test")
@AutoConfigureMockMvc
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "CAMERA_CHAIN_TEST_DB_PASSWORD", matches = ".+")
class VendorAccessTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired StoreRepository stores;
    @Autowired OrderRepository orders;
    @Autowired CommissionRepository commissions;
    @Autowired ProductRepository products;
    @Autowired UserAddressRepository addresses;
    @Autowired DeliveryRepository deliveries;
    @Autowired TransactionRepository transactions;
    @Autowired CartService cart;
    @Autowired OrderService checkout;
    @Autowired VendorOrderService vendorOrders;
    @Autowired ShipperAssignmentRepository assignments;
    @Autowired JwtTokenProvider jwt;
    @Autowired CustomUserDetailsService details;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void screensRespectRoleAndShopOwnership() throws Exception {
        Store first = shop("vendor1");
        Store second = shop("vendor2");
        mvc.perform(get("/vendor").header("Authorization", token("user"))).andExpect(status().isForbidden());
        mvc.perform(get("/vendor").param("storeId", first.getId().toString()).header("Authorization", token("vendor1")))
                .andExpect(status().isOk()).andExpect(view().name("vendor/dashboard"));

        var secondProduct = products.findByStoreIdOrderByIdDesc(second.getId(), org.springframework.data.domain.PageRequest.of(0, 1))
                .getContent().get(0).getId();
        mvc.perform(post("/vendor/products/{id}/visibility", secondProduct).param("active", "false")
                        .param("storeId", first.getId().toString()).header("Authorization", token("vendor1")))
                .andExpect(status().isNotFound());

        var secondOrder = orders.findByStoreIdOrderByCreatedAtDesc(second.getId(), org.springframework.data.domain.PageRequest.of(0, 1))
                .getContent().get(0).getId();
        mvc.perform(post("/vendor/orders/{id}/confirm", secondOrder).param("storeId", first.getId().toString())
                        .header("Authorization", token("vendor1"))).andExpect(status().isNotFound());
        mvc.perform(get("/vendor/vouchers").param("storeId", second.getId().toString())
                        .header("Authorization", token("vendor1"))).andExpect(status().isNotFound());

        mvc.perform(post("/vendor/stores/{id}/staff", first.getId()).param("email", "user@camera.test")
                .header("Authorization", token("vendor1"))).andExpect(status().is3xxRedirection());
        try {
            for (String path : List.of("/vendor/products", "/vendor/orders", "/vendor/chat")) {
                mvc.perform(get(path).param("storeId", first.getId().toString())
                        .header("Authorization", token("user"))).andExpect(status().isOk());
                mvc.perform(get(path).param("storeId", second.getId().toString())
                        .header("Authorization", token("user"))).andExpect(status().isNotFound());
            }
            for (String path : List.of("/vendor/wallet", "/vendor/vouchers",
                    "/vendor/stores/" + first.getId(), "/vendor/stores/" + first.getId() + "/staff")) {
                mvc.perform(get(path).param("storeId", first.getId().toString())
                        .header("Authorization", token("user"))).andExpect(status().isNotFound());
            }
            mvc.perform(post("/vendor/stores/{id}/staff", second.getId()).param("email", "user@camera.test")
                    .header("Authorization", token("vendor2"))).andExpect(status().is3xxRedirection());
        } finally {
            Long member = users.findByEmailIgnoreCase("user@camera.test").orElseThrow().getId();
            mvc.perform(post("/vendor/stores/{id}/staff/{member}/remove", first.getId(), member)
                    .header("Authorization", token("vendor1"))).andExpect(status().is3xxRedirection());
        }
        try {
            mvc.perform(get("/vendor/products").param("storeId", first.getId().toString())
                    .header("Authorization", token("user"))).andExpect(status().isNotFound());
            mvc.perform(get("/vendor/products").param("storeId", second.getId().toString())
                    .header("Authorization", token("user"))).andExpect(status().isOk());
        } finally {
            Long member = users.findByEmailIgnoreCase("user@camera.test").orElseThrow().getId();
            mvc.perform(post("/vendor/stores/{id}/staff/{member}/remove", second.getId(), member)
                    .header("Authorization", token("vendor2"))).andExpect(status().is3xxRedirection());
        }
        mvc.perform(get("/vendor/products").param("storeId", first.getId().toString())
                .header("Authorization", token("user"))).andExpect(status().isForbidden());
    }

    @Test
    void newVendorCanPrepareShopWhileItRemainsPending() throws Exception {
        var commission = commissions.findAll().get(0);
        mvc.perform(post("/vendor/register").header("Authorization", token("user2"))
                .param("name", "Cửa hàng thử").param("commissionId", commission.getId().toString()))
                .andExpect(status().is3xxRedirection());
        Store shop = shop("user2");
        mvc.perform(get("/vendor/products/edit").param("storeId", shop.getId().toString())
                        .header("Authorization", token("user2")))
                .andExpect(status().isOk()).andExpect(view().name("vendor/product"));
        mvc.perform(get("/stores/{id}", shop.getId())).andExpect(status().isNotFound());
        for (String path : List.of("/", "/stores", "/products")) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(content().string(not(containsString("Cửa hàng thử"))));
        }
    }

    @Test
    void invalidShopSubmissionRetainsEnteredText() throws Exception {
        var commission = commissions.findAll().get(0);
        mvc.perform(multipart("/vendor/register").param("name", " ").param("bio", "Giới thiệu cần giữ lại")
                        .param("commissionId", commission.getId().toString())
                        .header("Authorization", token("user2")))
                .andExpect(status().isOk()).andExpect(view().name("vendor/register"))
                .andExpect(content().string(containsString("Giới thiệu cần giữ lại")))
                .andExpect(content().string(containsString("Tên cửa hàng")));

        Store store = shop("vendor1");
        mvc.perform(multipart("/vendor/stores/{id}", store.getId())
                        .param("name", "Tên mới cần giữ").param("bio", "x".repeat(1001))
                        .header("Authorization", token("vendor1")))
                .andExpect(status().isOk()).andExpect(view().name("vendor/store"))
                .andExpect(content().string(containsString("Tên mới cần giữ")));
        assertThat(stores.findById(store.getId()).orElseThrow().getName()).isEqualTo(store.getName());
    }

    @Test
    void invalidProductDataAndBannedProductAreRejected() throws Exception {
        Store store = shop("vendor1");
        var product = products.findByStoreIdOrderByIdDesc(store.getId(), org.springframework.data.domain.PageRequest.of(0, 1))
                .getContent().get(0);
        String path = "/vendor/products/edit";
        var negativeStock = multipart(path).param("storeId", store.getId().toString())
                .param("name", "Sản phẩm thử").param("categoryId", product.getCategory().getId().toString())
                .param("price", "1000").param("stock", "-1").param("componentType", "ACCESSORY").param("brand", "Sony");
        mvc.perform(negativeStock.header("Authorization", token("vendor1")))
                .andExpect(status().isOk()).andExpect(model().attributeExists("error"));

        var excessiveSale = multipart(path).param("storeId", store.getId().toString())
                .param("name", "Sản phẩm thử").param("categoryId", product.getCategory().getId().toString())
                .param("price", "1000").param("salePrice", "1001").param("stock", "1")
                .param("componentType", "ACCESSORY").param("brand", "Sony");
        mvc.perform(excessiveSale.header("Authorization", token("vendor1")))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));

        var tooManyImages = multipart(path);
        for (int i = 0; i < 9; i++) {
            tooManyImages.file(new MockMultipartFile("images", "test.jpg", "image/jpeg", new byte[]{1}));
        }
        mvc.perform(tooManyImages.param("storeId", store.getId().toString())
                        .param("name", "Sản phẩm thử").param("categoryId", product.getCategory().getId().toString())
                        .param("price", "1000").param("stock", "1").param("componentType", "ACCESSORY")
                        .param("brand", "Sony").header("Authorization", token("vendor1")))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));

        ProductStatus before = product.getStatus();
        boolean activeBefore = product.isActive();
        try {
            product.setStatus(ProductStatus.BANNED);
            product.setActive(false);
            products.saveAndFlush(product);
            mvc.perform(post("/vendor/products/{id}/visibility", product.getId())
                            .param("storeId", store.getId().toString()).param("active", "true")
                            .header("Authorization", token("vendor1")))
                    .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
            assertThat(products.findById(product.getId()).orElseThrow().isActive()).isFalse();
        } finally {
            product.setStatus(before);
            product.setActive(activeBefore);
            products.saveAndFlush(product);
        }
    }

    @Test
    void vendorConfirmsOnlyPayableOrdersAndProcessesReturnOnce() {
        Store store = shop("vendor1");
        Long owner = store.getOwner().getId();
        Long buyer = users.findByEmailIgnoreCase("user@camera.test").orElseThrow().getId();
        Long shipper = users.findByEmailIgnoreCase("shipper@camera.test").orElseThrow().getId();
        var product = products.findById(1L).orElseThrow();
        var form = new CheckoutForm();
        form.setAddressId(addresses.findByUserIdOrderByDefaultAddressDescIdAsc(buyer).get(0).getId());
        form.setDeliveryId(deliveries.findByActiveTrueAndDeletedFalse().get(0).getId());
        form.setPaymentMethod(PaymentMethod.VNPAY);
        cart.addItem(buyer, product.getId(), null, 1);
        Long unpaid = checkout.placeOrders(buyer, form).get(0).getId();
        assertThatThrownBy(() -> vendorOrders.confirm(owner, store.getId(), unpaid))
                .isInstanceOf(BusinessException.class).hasMessageContaining("chưa được xác nhận thanh toán");
        checkout.cancelOrder(buyer, unpaid);

        form.setPaymentMethod(PaymentMethod.COD);
        cart.addItem(buyer, product.getId(), null, 1);
        var order = checkout.placeOrders(buyer, form).get(0);
        vendorOrders.confirm(owner, store.getId(), order.getId());
        assertThat(checkout.getUserOrderDetail(buyer, order.getId()).getStatus()).isEqualTo(OrderStatus.CONFIRMED);
        vendorOrders.assign(owner, store.getId(), order.getId(), shipper);
        Long assignment = assignments.findFirstByOrderIdOrderByIdDesc(order.getId()).orElseThrow().getId();
        vendorOrders.assign(owner, store.getId(), order.getId(), shipper);
        assertThat(assignments.findFirstByOrderIdOrderByIdDesc(order.getId()).orElseThrow().getId()).isEqualTo(assignment);
        for (OrderStatus state : List.of(OrderStatus.PICKED_UP, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            checkout.changeStatus(order.getId(), state, null);
        }
        BigDecimal proceeds = order.getSubtotal().subtract(order.getDiscount());
        BigDecimal rate = commissions.findById(store.getCommission().getId()).orElseThrow().getRatePercent();
        BigDecimal commission = proceeds.multiply(rate).movePointLeft(2).setScale(0, RoundingMode.FLOOR);
        assertThat(stores.findById(store.getId()).orElseThrow().getWallet())
                .isEqualByComparingTo(store.getWallet().add(proceeds).subtract(commission));
        checkout.requestReturn(buyer, order.getId(), "Đổi sản phẩm", null);
        vendorOrders.decideReturn(owner, store.getId(), order.getId(), true);
        assertThatThrownBy(() -> vendorOrders.decideReturn(owner, store.getId(), order.getId(), true))
                .isInstanceOf(BusinessException.class);
        assertThat(products.findById(product.getId()).orElseThrow().getStock()).isEqualTo(product.getStock());
        assertThat(stores.findById(store.getId()).orElseThrow().getWallet()).isEqualByComparingTo(store.getWallet());
    }

    @Test
    void vendorPagesRenderVietnameseStatusesAndFormattedTotals() throws Exception {
        Store store = shop("vendor1");
        var order = orders.findByStoreIdOrderByCreatedAtDesc(store.getId(), org.springframework.data.domain.PageRequest.of(0, 1))
                .getContent().get(0);
        String authorization = token("vendor1");
        mvc.perform(get("/vendor/stores").header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đã duyệt")));
        mvc.perform(get("/vendor/products").param("storeId", store.getId().toString()).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đã duyệt")));
        mvc.perform(get("/vendor/orders").param("storeId", store.getId().toString()).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Đã xác nhận")));
        mvc.perform(get("/vendor/orders/{id}", order.getId()).param("storeId", store.getId().toString())
                        .header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(content().string(containsString("₫")));
        mvc.perform(get("/vendor").param("storeId", store.getId().toString()).header("Authorization", authorization))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Trạng thái đơn đặt trong kỳ")));
    }

    @Test
    void savingShopProfileDoesNotOverwriteWalletCredit() {
        Long storeId = shop("vendor1").getId();
        BigDecimal previous = stores.findById(storeId).orElseThrow().getWallet();
        TransactionTemplate profile = new TransactionTemplate(transactionManager);
        TransactionTemplate credit = new TransactionTemplate(transactionManager);
        credit.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        profile.executeWithoutResult(outer -> {
            Store editing = stores.findById(storeId).orElseThrow();
            credit.executeWithoutResult(inner -> stores.adjustWallet(storeId, BigDecimal.TEN));
            editing.setBio("Thông tin cửa hàng cập nhật trong lúc ví được cộng");
        });
        assertThat(stores.findById(storeId).orElseThrow().getWallet()).isEqualByComparingTo(previous.add(BigDecimal.TEN));
    }

    @Test
    void shopVoucherAndWithdrawalFollowTheShopAndItsBalance() throws Exception {
        Store first = shop("vendor1");
        Store second = shop("vendor2");
        mvc.perform(post("/vendor/vouchers").param("storeId", first.getId().toString())
                        .param("code", "TV3-STORE").param("discountType", "AMOUNT").param("discountValue", "1000")
                        .param("quantity", "2").param("startAt", LocalDateTime.now().minusDays(1).toString())
                        .param("endAt", LocalDateTime.now().plusDays(1).toString())
                        .header("Authorization", token("vendor1")))
                .andExpect(status().is3xxRedirection());
        Long buyer = users.findByEmailIgnoreCase("user@camera.test").orElseThrow().getId();
        var product = products.findByStoreIdOrderByIdDesc(first.getId(), org.springframework.data.domain.PageRequest.of(0, 1))
                .getContent().get(0);
        cart.addItem(buyer, product.getId(), null, 1);
        var form = new CheckoutForm();
        form.setAddressId(addresses.findByUserIdOrderByDefaultAddressDescIdAsc(buyer).get(0).getId());
        form.setDeliveryId(deliveries.findByActiveTrueAndDeletedFalse().get(0).getId());
        form.setPaymentMethod(PaymentMethod.COD);
        form.setVoucherCode("TV3-STORE");
        Long order = checkout.placeOrders(buyer, form).get(0).getId();
        for (OrderStatus status : List.of(OrderStatus.CONFIRMED, OrderStatus.PICKED_UP, OrderStatus.SHIPPING, OrderStatus.DELIVERED)) {
            checkout.changeStatus(order, status, null);
        }
        BigDecimal wallet = stores.findById(first.getId()).orElseThrow().getWallet();
        mvc.perform(post("/vendor/wallet/withdraw").param("storeId", first.getId().toString())
                        .param("amount", "1000").param("bankDetails", "Tài khoản mẫu kiểm thử")
                        .header("Authorization", token("vendor1")))
                .andExpect(status().is3xxRedirection());
        assertThat(stores.findById(first.getId()).orElseThrow().getWallet()).isEqualByComparingTo(wallet.subtract(BigDecimal.valueOf(1000)));
        assertThat(transactions.findWalletEntries(first.getId(), org.springframework.data.domain.PageRequest.of(0, 10)))
                .anyMatch(entry -> entry.getType().equals("WITHDRAW") && entry.getStatus().equals("PENDING"));
        assertThat(transactions.sumPendingWithdrawals(first.getId())).contains(BigDecimal.valueOf(1000));
        mvc.perform(get("/vendor/wallet").param("storeId", first.getId().toString()).header("Authorization", token("vendor1")))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Rút tiền đang chờ duyệt")));
        BigDecimal after = stores.findById(first.getId()).orElseThrow().getWallet();
        mvc.perform(post("/vendor/wallet/withdraw").param("storeId", first.getId().toString())
                        .param("amount", after.add(BigDecimal.ONE).toPlainString()).param("bankDetails", "Tài khoản mẫu")
                        .header("Authorization", token("vendor1")))
                .andExpect(status().is3xxRedirection()).andExpect(flash().attributeExists("error"));
        assertThat(stores.findById(first.getId()).orElseThrow().getWallet()).isEqualByComparingTo(after);
        assertThat(transactions.sumPendingWithdrawals(first.getId())).contains(BigDecimal.valueOf(1000));
        mvc.perform(get("/vendor/wallet").param("storeId", second.getId().toString()).header("Authorization", token("vendor1")))
                .andExpect(status().isNotFound());
    }

    private String token(String name) {
        return "Bearer " + jwt.createToken((AppUserDetails) details.loadUserByUsername(name + "@camera.test"));
    }

    private Store shop(String name) {
        var owner = users.findByEmailIgnoreCase(name + "@camera.test").orElseThrow();
        return stores.findByOwnerIdOrderById(owner.getId()).get(0);
    }
}
