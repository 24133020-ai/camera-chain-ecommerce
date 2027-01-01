package com.camerachain;

import com.camerachain.dto.vendor.VendorForms.VoucherEdit;
import com.camerachain.entity.DiscountType;
import com.camerachain.entity.Store;
import com.camerachain.repository.OrderRepository;
import com.camerachain.repository.StoreRepository;
import com.camerachain.repository.UserRepository;
import com.camerachain.repository.VoucherRepository;
import com.camerachain.service.BusinessException;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.vendor.VendorFinanceService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@DirtiesContext
@EnabledIfEnvironmentVariable(named = "CAMERA_CHAIN_TEST_DB_PASSWORD", matches = ".+")
class VendorFinanceTest {
    @Autowired VendorFinanceService finance;
    @Autowired OrderService checkout;
    @Autowired StoreRepository stores;
    @Autowired UserRepository users;
    @Autowired OrderRepository orders;
    @Autowired VoucherRepository vouchers;

    @Test
    void dashboardCountsOnlyOrdersPlacedInTheSelectedPeriod() {
        Store shop = shop("vendor1");
        var order = orders.findByStoreIdOrderByCreatedAtDesc(shop.getId(), PageRequest.of(0, 1)).getContent().get(0);
        for (String period : List.of("day", "month", "year")) {
            order.setCreatedAt(LocalDateTime.now());
            orders.saveAndFlush(order);
            long count = orderCount(shop, period);
            assertThat(count).isPositive();

            order.setCreatedAt(LocalDateTime.now().minusYears(10));
            orders.saveAndFlush(order);
            assertThat(orderCount(shop, period)).as(period).isEqualTo(count - 1);
        }
    }

    @Test
    void vendorVoucherRespectsShopDateQuantityAndPercentage() {
        Store first = shop("vendor1");
        Store second = shop("vendor2");
        Long owner = first.getOwner().getId();
        LocalDateTime today = LocalDateTime.now();
        var available = new VoucherEdit("VENDOR-CHECK", DiscountType.PERCENT, BigDecimal.TEN,
                null, null, today.minusDays(1), today.plusDays(1), 1);
        finance.saveVoucher(owner, first.getId(), null, available);
        assertThat(checkout.validateVoucher(available.code(), BigDecimal.valueOf(1000), first.getId())).isPresent();
        assertThat(checkout.validateVoucher(available.code(), BigDecimal.valueOf(1000), second.getId())).isEmpty();
        var exhausted = vouchers.findByCodeIgnoreCase(available.code()).orElseThrow();
        exhausted.setUsed(exhausted.getQuantity());
        vouchers.saveAndFlush(exhausted);
        assertThat(checkout.validateVoucher(available.code(), BigDecimal.valueOf(1000), first.getId())).isEmpty();

        var expired = new VoucherEdit("VENDOR-OLD", DiscountType.PERCENT, BigDecimal.TEN,
                null, null, today.minusDays(2), today.minusDays(1), 1);
        finance.saveVoucher(owner, first.getId(), null, expired);
        assertThat(checkout.validateVoucher(expired.code(), BigDecimal.valueOf(1000), first.getId())).isEmpty();

        var invalid = new VoucherEdit("VENDOR-INVALID", DiscountType.PERCENT, BigDecimal.valueOf(101),
                null, null, today.minusDays(1), today.plusDays(1), 1);
        assertThatThrownBy(() -> finance.saveVoucher(owner, first.getId(), null, invalid))
                .isInstanceOf(BusinessException.class);
    }

    private long orderCount(Store shop, String period) {
        return finance.dashboard(shop.getOwner().getId(), shop.getId(), period).statuses()
                .stream().mapToLong(OrderRepository.StatusCount::getTotal).sum();
    }

    private Store shop(String vendor) {
        Long owner = users.findByEmailIgnoreCase(vendor + "@camera.test").orElseThrow().getId();
        return stores.findByOwnerIdOrderById(owner).get(0);
    }
}
