package com.camerachain.service.admin;

import com.camerachain.entity.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface AdminManageService {
    Map<String, Object> getDashboardStats(String period, LocalDate fromDate, LocalDate toDate);

    List<User> listUsers(String keyword);
    void toggleUserActive(Long userId);
    void updateUserLevel(Long userId, Long levelId);
    void updateUserRole(Long currentAdminId, Long userId, Long roleId);
    List<Role> listRoles();

    List<Store> listStores(StoreStatus status);
    void updateStoreStatus(Long storeId, StoreStatus status);
    void updateStoreLevel(Long storeId, Long levelId);
    List<User> listManagers();
    void assignStoreManager(Long storeId, Long managerId);

    List<Product> listProducts(ProductStatus status);
    void updateProductStatus(Long productId, ProductStatus status);

    List<Category> listAllCategories();
    void saveCategory(String name, String slug, Long parentId);
    void updateCategory(Long categoryId, String name, String slug);
    void toggleCategoryActive(Long categoryId);

    List<Style> listAllStyles();
    void saveStyle(String name);
    void saveStyleValue(Long styleId, String value);
    void toggleStyleActive(Long styleId);

    List<Commission> listCommissions();
    void saveCommission(String name, BigDecimal ratePercent, String description);
    void updateCommission(Long commissionId, BigDecimal ratePercent);

    List<Voucher> listVouchers();
    void saveVoucher(String code, DiscountType discountType, BigDecimal discountValue, BigDecimal minOrder, BigDecimal maxDiscount, Integer quantity);
    void toggleVoucherActive(Long voucherId);

    List<Delivery> listDeliveries();
    void saveDelivery(String name, String description, BigDecimal baseFee);
    void updateDelivery(Long deliveryId, String name, BigDecimal baseFee);
    void toggleDeliveryActive(Long deliveryId);

    List<Transaction> listTransactions(String type, String status);
    void approveWithdrawal(Long txId);
    void rejectWithdrawal(Long txId, String reason);
    void confirmRefund(Long txId);
    List<UserLevel> listUserLevels();
    void saveUserLevel(String name, Integer minPoint, BigDecimal discountPercent);
    List<StoreLevel> listStoreLevels();
    void saveStoreLevel(String name, Integer minPoint, BigDecimal discountPercent);

    List<Store> listStoresForManager(Long managerId);
    List<Order> listOrdersForManager(Long managerId, OrderStatus status, Long storeId);
    List<Product> listProductsForManager(Long managerId, ProductStatus status);
    void updateProductStatusForManager(Long managerId, Long productId, ProductStatus status);
    void assignOrderToShipper(Long managerId, Long orderId, Long shipperId, String note);
    List<User> listShippers();
}
