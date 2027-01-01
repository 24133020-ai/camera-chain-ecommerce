package com.camerachain.service.impl;

import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.admin.AdminManageService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

@Service
public class AdminManageServiceImpl implements AdminManageService {

    private final UserRepository userRepo;
    private final UserLevelRepository userLevelRepo;
    private final StoreRepository storeRepo;
    private final StoreLevelRepository storeLevelRepo;
    private final ProductRepository productRepo;
    private final CategoryRepository categoryRepo;
    private final StyleRepository styleRepo;
    private final StyleValueRepository styleValueRepo;
    private final CommissionRepository commissionRepo;
    private final VoucherRepository voucherRepo;
    private final DeliveryRepository deliveryRepo;
    private final TransactionRepository transactionRepo;
    private final OrderRepository orderRepo;
    private final ShipperAssignmentRepository assignmentRepo;
    private final RoleRepository roleRepo;

    public AdminManageServiceImpl(UserRepository userRepo, UserLevelRepository userLevelRepo, StoreRepository storeRepo,
                                  StoreLevelRepository storeLevelRepo, ProductRepository productRepo, CategoryRepository categoryRepo,
                                  StyleRepository styleRepo, StyleValueRepository styleValueRepo, CommissionRepository commissionRepo,
                                  VoucherRepository voucherRepo, DeliveryRepository deliveryRepo, TransactionRepository transactionRepo,
                                  OrderRepository orderRepo, ShipperAssignmentRepository assignmentRepo, RoleRepository roleRepo) {
        this.userRepo = userRepo; this.userLevelRepo = userLevelRepo; this.storeRepo = storeRepo;
        this.storeLevelRepo = storeLevelRepo; this.productRepo = productRepo; this.categoryRepo = categoryRepo;
        this.styleRepo = styleRepo; this.styleValueRepo = styleValueRepo; this.commissionRepo = commissionRepo;
        this.voucherRepo = voucherRepo; this.deliveryRepo = deliveryRepo; this.transactionRepo = transactionRepo;
        this.orderRepo = orderRepo; this.assignmentRepo = assignmentRepo; this.roleRepo = roleRepo;
    }

    @Override
    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardStats(String period, LocalDate fromDate, LocalDate toDate) {
        Map<String, Object> stats = new LinkedHashMap<>();
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime since = fromDate != null ? fromDate.atStartOfDay() : switch (period == null ? "month" : period) {
            case "day" -> now.minusDays(1);
            case "year" -> now.minusYears(1);
            default -> now.minusMonths(1);
        };
        LocalDateTime until = toDate != null ? toDate.atTime(23, 59, 59) : now.plusDays(1);

        List<Order> allOrders = orderRepo.findAll();
        List<Order> filteredOrders = allOrders.stream()
                .filter(o -> o.getCreatedAt() == null || (!o.getCreatedAt().isBefore(since) && !o.getCreatedAt().isAfter(until)))
                .toList();
        BigDecimal totalRevenue = filteredOrders.stream()
                .filter(o -> o.getStatus() == OrderStatus.DELIVERED && o.getTotal() != null)
                .map(Order::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        long deliveredCount = filteredOrders.stream().filter(o -> o.getStatus() == OrderStatus.DELIVERED).count();
        long shippingCount = filteredOrders.stream().filter(o -> o.getStatus() == OrderStatus.SHIPPING || o.getStatus() == OrderStatus.PICKED_UP).count();
        long pendingCount = filteredOrders.stream().filter(o -> o.getStatus() == OrderStatus.NEW || o.getStatus() == OrderStatus.CONFIRMED).count();
        long cancelledCount = filteredOrders.stream().filter(o -> o.getStatus() == OrderStatus.CANCELLED || o.getStatus() == OrderStatus.RETURN_REFUND).count();

        long newUsers = userRepo.findAll().stream()
                .filter(u -> u.getCreatedAt() != null && !u.getCreatedAt().isBefore(since) && !u.getCreatedAt().isAfter(until))
                .count();
        long newStores = storeRepo.findAll().stream()
                .filter(s -> s.getCreatedAt() != null && !s.getCreatedAt().isBefore(since) && !s.getCreatedAt().isAfter(until))
                .count();

        stats.put("period", period == null ? "month" : period);
        stats.put("fromDate", fromDate != null ? fromDate : since.toLocalDate());
        stats.put("toDate", toDate != null ? toDate : now.toLocalDate());
        stats.put("fromDateLabel", (fromDate != null ? fromDate : since.toLocalDate()).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        stats.put("toDateLabel", (toDate != null ? toDate : now.toLocalDate()).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        stats.put("totalUsers", userRepo.count());
        stats.put("newUsers", newUsers);
        stats.put("totalStores", storeRepo.count());
        stats.put("newStores", newStores);
        stats.put("totalProducts", productRepo.count());
        stats.put("totalOrders", filteredOrders.size());
        stats.put("totalRevenue", totalRevenue);
        stats.put("deliveredCount", deliveredCount);
        stats.put("shippingCount", shippingCount);
        stats.put("pendingCount", pendingCount);
        stats.put("cancelledCount", cancelledCount);
        Map<Long, BigDecimal> storeRevenue = new HashMap<>();
        Map<Long, Long> productSold = new HashMap<>();
        for (Order o : filteredOrders) {
            if (o.getStatus() == OrderStatus.DELIVERED) {
                if (o.getStore() != null && o.getTotal() != null) {
                    storeRevenue.merge(o.getStore().getId(), o.getTotal(), BigDecimal::add);
                }
                if (o.getItems() != null) {
                    for (OrderItem item : o.getItems()) {
                        if (item.getProduct() != null) {
                            productSold.merge(item.getProduct().getId(), (long) item.getQuantity(), Long::sum);
                        }
                    }
                }
            }
        }
        stats.put("storeRevenue", storeRevenue);
        stats.put("productSold", productSold);
        stats.put("topStores", storeRepo.findAll().stream()
                .sorted((a, b) -> storeRevenue.getOrDefault(b.getId(), BigDecimal.ZERO)
                        .compareTo(storeRevenue.getOrDefault(a.getId(), BigDecimal.ZERO)))
                .limit(5).toList());
        stats.put("topProducts", productRepo.findAll().stream()
                .sorted((a, b) -> Long.compare(
                        productSold.getOrDefault(b.getId(), 0L),
                        productSold.getOrDefault(a.getId(), 0L)))
                .limit(5).toList());
        return stats;
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> listUsers(String keyword) {
        List<User> all = userRepo.findAll();
        if (keyword == null || keyword.isBlank()) return all;
        String q = keyword.trim().toLowerCase();
        return all.stream()
                .filter(u -> (u.getFullName() != null && u.getFullName().toLowerCase().contains(q))
                        || (u.getEmail() != null && u.getEmail().toLowerCase().contains(q)))
                .toList();
    }

    @Override
    @Transactional
    public void toggleUserActive(Long userId) {
        User u = userRepo.findById(userId).orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
        if (u.getRole() != null && u.getRole().getName() == RoleName.ADMIN) {
            throw new BusinessException("Không thể khóa tài khoản Quản trị viên (ADMIN).");
        }
        u.setLocked(!u.isLocked());
        userRepo.save(u);
    }

    @Override
    @Transactional
    public void updateUserLevel(Long userId, Long levelId) {
        User u = userRepo.findById(userId).orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
        UserLevel level = userLevelRepo.findById(levelId).orElseThrow(() -> new NotFoundException("Không tìm thấy cấp độ"));
        u.setLevel(level);
        userRepo.save(u);
    }

    @Override
    @Transactional
    public void updateUserRole(Long currentAdminId, Long userId, Long roleId) {
        if (currentAdminId != null && currentAdminId.equals(userId)) {
            throw new BusinessException("Không thể tự thay đổi vai trò của chính mình.");
        }
        User u = userRepo.findById(userId).orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
        Role role = roleRepo.findById(roleId).orElseThrow(() -> new NotFoundException("Không tìm thấy vai trò"));
        u.setRole(role);
        userRepo.save(u);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Role> listRoles() {
        return roleRepo.findAll();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Store> listStores(StoreStatus status) {
        List<Store> all = storeRepo.findAll();
        if (status == null) return all;
        return all.stream().filter(s -> s.getStatus() == status).toList();
    }

    @Override
    @Transactional
    public void updateStoreStatus(Long storeId, StoreStatus status) {
        Store s = storeRepo.findById(storeId).orElseThrow(() -> new NotFoundException("Không tìm thấy cửa hàng"));
        s.setStatus(status);
        storeRepo.save(s);
    }

    @Override
    @Transactional
    public void updateStoreLevel(Long storeId, Long levelId) {
        Store s = storeRepo.findById(storeId).orElseThrow(() -> new NotFoundException("Không tìm thấy cửa hàng"));
        StoreLevel level = storeLevelRepo.findById(levelId).orElseThrow(() -> new NotFoundException("Không tìm thấy cấp độ cửa hàng"));
        s.setLevel(level);
        storeRepo.save(s);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Product> listProducts(ProductStatus status) {
        List<Product> all = productRepo.findAll();
        if (status == null) return all;
        return all.stream().filter(p -> p.getStatus() == status).toList();
    }

    @Override
    @Transactional
    public void updateProductStatus(Long productId, ProductStatus status) {
        Product p = productRepo.findById(productId).orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm"));
        p.setStatus(status);
        p.setActive(status == ProductStatus.APPROVED);
        productRepo.save(p);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Category> listAllCategories() {
        return categoryRepo.findAll();
    }

    private String toSlug(String input) {
        String normalized = Normalizer.normalize(input.trim().toLowerCase(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .replace('đ', 'd')
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        return normalized.isBlank() ? "danh-muc" : normalized;
    }

    @Override
    @Transactional
    public void saveCategory(String name, String slug, Long parentId) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên danh mục không được để trống");
        String finalSlug = toSlug((slug == null || slug.isBlank()) ? name : slug);
        boolean slugExists = categoryRepo.findAll().stream().anyMatch(cat -> finalSlug.equalsIgnoreCase(cat.getSlug()));
        if (slugExists) throw new BusinessException("Slug danh mục '" + finalSlug + "' đã tồn tại.");
        Category c = new Category();
        c.setName(name.trim());
        c.setSlug(finalSlug);
        c.setDeleted(false);
        if (parentId != null) {
            c.setParent(categoryRepo.findById(parentId).orElse(null));
        }
        categoryRepo.save(c);
    }

    @Override
    @Transactional
    public void updateCategory(Long categoryId, String name, String slug) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên danh mục không được để trống");
        Category c = categoryRepo.findById(categoryId).orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
        String finalSlug = toSlug((slug == null || slug.isBlank()) ? name : slug);
        boolean slugExists = categoryRepo.findAll().stream()
                .anyMatch(cat -> finalSlug.equalsIgnoreCase(cat.getSlug()) && !cat.getId().equals(categoryId));
        if (slugExists) throw new BusinessException("Slug danh mục '" + finalSlug + "' đã tồn tại.");
        c.setName(name.trim());
        c.setSlug(finalSlug);
        categoryRepo.save(c);
    }

    @Override
    @Transactional
    public void toggleCategoryActive(Long categoryId) {
        Category c = categoryRepo.findById(categoryId).orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
        c.setDeleted(!c.isDeleted());
        categoryRepo.save(c);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Style> listAllStyles() {
        return styleRepo.findAll();
    }

    @Override
    @Transactional
    public void saveStyle(String name) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên thuộc tính không được để trống");
        Style s = new Style();
        s.setName(name.trim());
        s.setDeleted(false);
        styleRepo.save(s);
    }

    @Override
    @Transactional
    public void saveStyleValue(Long styleId, String value) {
        if (value == null || value.isBlank()) throw new BusinessException("Giá trị thuộc tính không được để trống");
        Style s = styleRepo.findById(styleId).orElseThrow(() -> new NotFoundException("Không tìm thấy thuộc tính"));
        StyleValue sv = new StyleValue();
        sv.setStyle(s);
        sv.setValueName(value.trim());
        sv.setDeleted(false);
        styleValueRepo.save(sv);
    }

    @Override
    @Transactional
    public void toggleStyleActive(Long styleId) {
        Style s = styleRepo.findById(styleId).orElseThrow(() -> new NotFoundException("Không tìm thấy thuộc tính"));
        s.setDeleted(!s.isDeleted());
        styleRepo.save(s);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Commission> listCommissions() {
        return commissionRepo.findAll();
    }

    @Override
    @Transactional
    public void saveCommission(String name, BigDecimal ratePercent, String description) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên gói hoa hồng không được để trống");
        if (ratePercent == null || ratePercent.compareTo(BigDecimal.ZERO) < 0 || ratePercent.compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessException("Tỷ lệ hoa hồng phải nằm trong khoảng 0 - 100%.");
        }
        Commission c = new Commission();
        c.setName(name.trim());
        c.setRatePercent(ratePercent != null ? ratePercent : BigDecimal.ZERO);
        c.setDescription(description);
        c.setActive(true);
        commissionRepo.save(c);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Voucher> listVouchers() {
        return voucherRepo.findAll();
    }

    @Override
    @Transactional
    public void saveVoucher(String code, DiscountType discountType, BigDecimal discountValue, BigDecimal minOrder, BigDecimal maxDiscount, Integer quantity) {
        if (code == null || code.isBlank()) throw new BusinessException("Mã voucher không được để trống");
        String normalizedCode = code.trim().toUpperCase();
        boolean exists = voucherRepo.findAll().stream().anyMatch(v -> normalizedCode.equalsIgnoreCase(v.getCode()));
        if (exists) throw new BusinessException("Mã voucher '" + normalizedCode + "' đã tồn tại.");
        if (discountType == DiscountType.PERCENT && (discountValue == null || discountValue.compareTo(BigDecimal.ZERO) <= 0 || discountValue.compareTo(new BigDecimal("100")) > 0)) {
            throw new BusinessException("Voucher giảm theo % phải nằm trong khoảng 1 - 100%.");
        }
        Voucher v = new Voucher();
        v.setCode(normalizedCode);
        v.setScope(VoucherScope.PLATFORM);
        v.setDiscountType(discountType != null ? discountType : DiscountType.PERCENT);
        v.setDiscountValue(discountValue != null ? discountValue : BigDecimal.ZERO);
        v.setMinOrder(minOrder != null ? minOrder : BigDecimal.ZERO);
        v.setMaxDiscount(maxDiscount);
        v.setQuantity(quantity != null && quantity > 0 ? quantity : 100);
        v.setStartAt(LocalDateTime.now());
        v.setEndAt(LocalDateTime.now().plusMonths(3));
        v.setActive(true);
        voucherRepo.save(v);
    }

    @Override
    @Transactional
    public void toggleVoucherActive(Long voucherId) {
        Voucher v = voucherRepo.findById(voucherId).orElseThrow(() -> new NotFoundException("Không tìm thấy voucher"));
        v.setActive(!v.isActive());
        voucherRepo.save(v);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Delivery> listDeliveries() {
        return deliveryRepo.findAll();
    }

    @Override
    @Transactional
    public void saveDelivery(String name, String description, BigDecimal baseFee) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên đơn vị vận chuyển không được để trống");
        if (baseFee != null && baseFee.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Phí vận chuyển không được âm.");
        }
        Delivery d = new Delivery();
        d.setName(name.trim());
        d.setDescription(description);
        d.setFee(baseFee != null ? baseFee : BigDecimal.ZERO);
        d.setActive(true);
        deliveryRepo.save(d);
    }

    @Override
    @Transactional
    public void updateDelivery(Long deliveryId, String name, BigDecimal baseFee) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên đơn vị vận chuyển không được để trống");
        if (baseFee != null && baseFee.compareTo(BigDecimal.ZERO) < 0) throw new BusinessException("Phí vận chuyển không được âm.");
        Delivery d = deliveryRepo.findById(deliveryId).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn vị vận chuyển"));
        d.setName(name.trim());
        d.setFee(baseFee != null ? baseFee : BigDecimal.ZERO);
        deliveryRepo.save(d);
    }

    @Override
    @Transactional
    public void toggleDeliveryActive(Long deliveryId) {
        Delivery d = deliveryRepo.findById(deliveryId).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn vị vận chuyển"));
        d.setActive(!d.isActive());
        deliveryRepo.save(d);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Transaction> listTransactions(String type, String status) {
        return transactionRepo.findAll().stream()
                .filter(t -> type == null || type.isBlank() || type.equalsIgnoreCase(t.getType()))
                .filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus()))
                .toList();
    }

    @Override
    @Transactional
    public void approveWithdrawal(Long txId) {
        Transaction tx = transactionRepo.findById(txId).orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        if (!"WITHDRAW".equalsIgnoreCase(tx.getType()) && !"WITHDRAWAL".equalsIgnoreCase(tx.getType())) {
            throw new BusinessException("Giao dịch này không phải yêu cầu rút tiền.");
        }
        if (!"PENDING".equalsIgnoreCase(tx.getStatus())) {
            throw new BusinessException("Yêu cầu rút tiền đã được xử lý trước đó.");
        }
        tx.setStatus("SUCCESS");
        transactionRepo.save(tx);
    }

    @Override
    @Transactional
    public void rejectWithdrawal(Long txId, String reason) {
        Transaction tx = transactionRepo.findById(txId).orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        if (!"WITHDRAW".equalsIgnoreCase(tx.getType()) && !"WITHDRAWAL".equalsIgnoreCase(tx.getType())) {
            throw new BusinessException("Giao dịch này không phải yêu cầu rút tiền.");
        }
        if (!"PENDING".equalsIgnoreCase(tx.getStatus())) {
            throw new BusinessException("Yêu cầu rút tiền đã được xử lý trước đó.");
        }
        tx.setStatus("REJECTED");
        if (reason != null && !reason.isBlank()) {
            tx.setNote((tx.getNote() != null ? tx.getNote() + " | " : "") + "Từ chối: " + reason.trim());
        }
        if (tx.getStore() != null && tx.getAmount() != null) {
            Store store = tx.getStore();
            store.setWallet((store.getWallet() != null ? store.getWallet() : BigDecimal.ZERO).add(tx.getAmount()));
            storeRepo.save(store);
        }
        transactionRepo.save(tx);
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserLevel> listUserLevels() {
        return userLevelRepo.findAll();
    }

    @Override
    @Transactional
    public void saveUserLevel(String name, Integer minPoint, BigDecimal discountPercent) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên cấp độ không được để trống");
        UserLevel lv = new UserLevel();
        lv.setName(name.trim());
        lv.setMinPoint(minPoint != null ? minPoint : 0);
        lv.setDiscountPercent(discountPercent != null ? discountPercent.intValue() : 0);
        userLevelRepo.save(lv);
    }

    @Override
    @Transactional(readOnly = true)
    public List<StoreLevel> listStoreLevels() {
        return storeLevelRepo.findAll();
    }

    @Override
    @Transactional
    public void saveStoreLevel(String name, Integer minPoint, BigDecimal discountPercent) {
        if (name == null || name.isBlank()) throw new BusinessException("Tên cấp độ cửa hàng không được để trống");
        StoreLevel lv = new StoreLevel();
        lv.setName(name.trim());
        lv.setMinPoint(minPoint != null ? minPoint : 0);
        lv.setDiscountPercent(discountPercent != null ? discountPercent.intValue() : 0);
        storeLevelRepo.save(lv);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Store> listStoresForManager(Long managerId) {
        return storeRepo.findAll().stream()
                .filter(s -> s.getManager() != null && s.getManager().getId().equals(managerId))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Order> listOrdersForManager(Long managerId, OrderStatus status, Long storeId) {
        Set<Long> managedStoreIds = listStoresForManager(managerId).stream().map(Store::getId).collect(java.util.stream.Collectors.toSet());
        return orderRepo.findAll().stream()
                .filter(o -> o.getStore() != null && managedStoreIds.contains(o.getStore().getId()))
                .filter(o -> storeId == null || o.getStore().getId().equals(storeId))
                .filter(o -> status == null || o.getStatus() == status)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Product> listProductsForManager(Long managerId, ProductStatus status) {
        Set<Long> managedStoreIds = listStoresForManager(managerId).stream().map(Store::getId).collect(java.util.stream.Collectors.toSet());
        return productRepo.findAll().stream()
                .filter(p -> p.getStore() != null && managedStoreIds.contains(p.getStore().getId()))
                .filter(p -> status == null || p.getStatus() == status)
                .toList();
    }

    @Override
    @Transactional
    public void updateProductStatusForManager(Long managerId, Long productId, ProductStatus status) {
        Product p = productRepo.findById(productId).orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm"));
        if (p.getStore() == null || p.getStore().getManager() == null || !p.getStore().getManager().getId().equals(managerId)) {
            throw new BusinessException("Bạn không có quyền duyệt sản phẩm của cửa hàng ngoài phạm vi quản lý.");
        }
        p.setStatus(status);
        p.setActive(status == ProductStatus.APPROVED);
        productRepo.save(p);
    }

    @Override
    @Transactional
    public void assignOrderToShipper(Long managerId, Long orderId, Long shipperId, String note) {
        Order order = orderRepo.findById(orderId).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        if (order.getStore() == null || order.getStore().getManager() == null || !order.getStore().getManager().getId().equals(managerId)) {
            throw new BusinessException("Bạn không có quyền phân công đơn hàng của cửa hàng ngoài phạm vi quản lý.");
        }
        if (order.getStatus() != OrderStatus.CONFIRMED && order.getStatus() != OrderStatus.RETURN_REFUND) {
            throw new BusinessException("Chỉ có thể phân công Shipper cho đơn hàng đã được Shop xác nhận (CONFIRMED).");
        }
        if (order.getStatus() == OrderStatus.RETURN_REFUND) {
            if (order.getPaymentStatus() == PaymentStatus.REFUNDED || order.getPaymentStatus() == PaymentStatus.PAID) {
                throw new BusinessException("Không thể giao lại đơn hàng đã thanh toán hoặc đã hoàn tiền.");
            }
            order.setStatus(OrderStatus.CONFIRMED);
            orderRepo.save(order);
        } else {
            boolean alreadyAssigned = assignmentRepo.findAll().stream()
                    .anyMatch(sa -> sa.getOrder() != null && sa.getOrder().getId().equals(orderId));
            if (alreadyAssigned) {
                throw new BusinessException("Đơn hàng #" + orderId + " đã được phân công cho Shipper trước đó.");
            }
        }
        User shipper = userRepo.findById(shipperId).orElseThrow(() -> new NotFoundException("Không tìm thấy Shipper"));
        if (shipper.getRole() == null || shipper.getRole().getName() != RoleName.SHIPPER || shipper.isLocked()) {
            throw new BusinessException("Tài khoản được chọn không phải Shipper đang hoạt động.");
        }
        ShipperAssignment sa = new ShipperAssignment();
        sa.setOrder(order);
        sa.setShipper(shipper);
        sa.setAssignedAt(LocalDateTime.now());
        sa.setNote(note);
        assignmentRepo.save(sa);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> listShippers() {
        return userRepo.findAll().stream()
                .filter(u -> u.getRole() != null && u.getRole().getName() == RoleName.SHIPPER)
                .toList();
    }
}
