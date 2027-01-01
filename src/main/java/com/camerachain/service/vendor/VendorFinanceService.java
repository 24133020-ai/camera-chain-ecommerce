package com.camerachain.service.vendor;

import com.camerachain.dto.vendor.VendorForms.VoucherEdit;
import com.camerachain.dto.vendor.VendorForms.Withdrawal;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
@Transactional(readOnly = true)
public class VendorFinanceService {
    private final StoreService access;
    private final StoreRepository stores;
    private final VoucherRepository vouchers;
    private final TransactionRepository transactions;
    private final OrderRepository orders;
    private final OrderItemRepository lines;

    public VendorFinanceService(StoreService access, StoreRepository stores, VoucherRepository vouchers,
                                TransactionRepository transactions, OrderRepository orders, OrderItemRepository lines) {
        this.access = access;
        this.stores = stores;
        this.vouchers = vouchers;
        this.transactions = transactions;
        this.orders = orders;
        this.lines = lines;
    }

    public List<Voucher> vouchers(Long userId, Long storeId) {
        access.requireOwner(userId, storeId);
        return vouchers.findByStoreIdAndScopeOrderByIdDesc(storeId, VoucherScope.SHOP);
    }

    public Voucher voucher(Long userId, Long storeId, Long voucherId) {
        access.requireOwner(userId, storeId);
        return shopVoucher(storeId, voucherId);
    }

    @Transactional
    public void saveVoucher(Long userId, Long storeId, Long voucherId, VoucherEdit form) {
        Store store = access.requireOwner(userId, storeId);
        Voucher voucher = voucherId == null ? new Voucher() : lockShopVoucher(storeId, voucherId);
        if (form.discountType() == DiscountType.PERCENT && form.discountValue().compareTo(BigDecimal.valueOf(100)) > 0) {
            throw new BusinessException("Phần trăm giảm giá phải từ 1 đến 100");
        }
        if (!form.endAt().isAfter(form.startAt()) || form.quantity() < voucher.getUsed()) {
            throw new BusinessException("Kiểm tra lại thời gian hoặc số lượt sử dụng voucher");
        }
        String code = form.code().toUpperCase(Locale.ROOT);
        if (vouchers.findByCodeIgnoreCase(code).filter(existing -> !existing.getId().equals(voucherId)).isPresent()) {
            throw new BusinessException("Mã giảm giá đã tồn tại");
        }
        voucher.setStore(store);
        voucher.setScope(VoucherScope.SHOP);
        voucher.setCode(code);
        voucher.setDiscountType(form.discountType());
        voucher.setDiscountValue(form.discountValue());
        voucher.setMinOrder(form.minOrder());
        voucher.setMaxDiscount(form.maxDiscount());
        voucher.setStartAt(form.startAt());
        voucher.setEndAt(form.endAt());
        voucher.setQuantity(form.quantity());
        vouchers.save(voucher);
    }

    @Transactional
    public void setVoucherActive(Long userId, Long storeId, Long voucherId, boolean active) {
        access.requireOwner(userId, storeId);
        lockShopVoucher(storeId, voucherId).setActive(active);
    }

    public Page<Transaction> wallet(Long userId, Long storeId, Pageable page) {
        access.requireOwner(userId, storeId);
        return transactions.findWalletEntries(storeId, page);
    }

    public BigDecimal pendingWithdrawals(Long userId, Long storeId) {
        access.requireOwner(userId, storeId);
        return transactions.sumPendingWithdrawals(storeId).orElse(BigDecimal.ZERO);
    }

    @Transactional
    public void withdraw(Long userId, Long storeId, Withdrawal form) {
        Store store = access.requireOwner(userId, storeId);
        if (stores.reserveWithdrawal(storeId, form.amount()) != 1) {
            throw new BusinessException("Số dư khả dụng không đủ");
        }
        Transaction transaction = new Transaction();
        transaction.setStore(store);
        transaction.setType("WITHDRAW");
        transaction.setAmount(form.amount());
        transaction.setStatus("PENDING");
        transaction.setNote(form.bankDetails().strip());
        transactions.save(transaction);
    }

    public Dashboard dashboard(Long userId, Long storeId, String period) {
        access.requireOwner(userId, storeId);
        LocalDate today = LocalDate.now();
        LocalDate start = switch (period) {
            case "year" -> today.withDayOfYear(1).minusYears(4);
            case "month" -> today.withDayOfMonth(1).minusMonths(11);
            default -> today.minusDays(13);
        };
        var trend = new LinkedHashMap<String, BigDecimal>();
        for (LocalDate date = start; !date.isAfter(today); date = next(date, period)) {
            trend.put(bucket(date, period), BigDecimal.ZERO);
        }
        for (Transaction entry : transactions.findByStoreIdAndTypeInAndCreatedAtGreaterThanEqualOrderByCreatedAt(
                storeId, List.of("SALE", "SALE_REVERSAL", "COMMISSION"), start.atStartOfDay())) {
            String key = bucket(entry.getCreatedAt().toLocalDate(), period);
            BigDecimal delta = entry.getType().equals("SALE") ? entry.getAmount() : entry.getAmount().negate();
            trend.computeIfPresent(key, (label, previous) -> previous.add(delta));
        }
        List<OrderItemRepository.TopProduct> products = lines.findTopProducts(storeId, OrderStatus.DELIVERED,
                start.atStartOfDay(), PageRequest.of(0, 8));
        var statuses = orders.countByStatus(storeId, start.atStartOfDay(), today.plusDays(1).atStartOfDay());
        BigDecimal revenue = trend.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new Dashboard(revenue, trend, products, statuses);
    }

    public record Dashboard(BigDecimal revenue, Map<String, BigDecimal> trend, List<OrderItemRepository.TopProduct> products,
                            List<OrderRepository.StatusCount> statuses) { }

    private LocalDate next(LocalDate date, String period) {
        return switch (period) {
            case "year" -> date.plusYears(1);
            case "month" -> date.plusMonths(1);
            default -> date.plusDays(1);
        };
    }

    private String bucket(LocalDate date, String period) {
        return date.format(DateTimeFormatter.ofPattern(switch (period) {
            case "year" -> "uuuu";
            case "month" -> "MM/uuuu";
            default -> "dd/MM";
        }));
    }

    private Voucher shopVoucher(Long storeId, Long voucherId) {
        return vouchers.findByIdAndStoreIdAndScope(voucherId, storeId, VoucherScope.SHOP)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy voucher trong cửa hàng"));
    }

    private Voucher lockShopVoucher(Long storeId, Long id) {
        return vouchers.lockShopVoucher(id, storeId, VoucherScope.SHOP)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy voucher trong cửa hàng"));
    }
}
