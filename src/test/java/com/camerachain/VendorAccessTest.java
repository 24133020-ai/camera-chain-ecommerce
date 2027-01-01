package com.camerachain;

import com.camerachain.dto.CheckoutForm;
import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.PaymentMethod;
import com.camerachain.entity.Store;
import com.camerachain.repository.*;
import com.camerachain.security.AppUserDetails;
import com.camerachain.security.JwtTokenProvider;
import com.camerachain.security.CustomUserDetailsService;
import com.camerachain.service.cart.CartService;
import com.camerachain.service.checkout.OrderService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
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
            mvc.perform(get("/vendor/products").param("storeId", first.getId().toString())
                            .header("Authorization", token("user"))).andExpect(status().isOk());
            mvc.perform(get("/vendor/wallet").param("storeId", first.getId().toString())
                            .header("Authorization", token("user"))).andExpect(status().isNotFound());
        } finally {
            Long member = users.findByEmailIgnoreCase("user@camera.test").orElseThrow().getId();
            mvc.perform(post("/vendor/stores/{id}/staff/{member}/remove", first.getId(), member)
                    .header("Authorization", token("vendor1"))).andExpect(status().is3xxRedirection());
        }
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
