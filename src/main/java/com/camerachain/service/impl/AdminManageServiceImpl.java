package com.camerachain.service.impl;

import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.admin.AdminManageService;
import com.camerachain.service.checkout.OrderService;
import com.camerachain.service.realtime.NotifyService;
import com.camerachain.service.shipper.ShipperService;
import org.springframework.data.domain.Sort;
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
    private final OrderService orderService;
    private final ShipperService shipperService;
    private final NotifyService notifications;
    private final RoleRepository roleRepo;

    public AdminManageServiceImpl(UserRepository userRepo, UserLevelRepository userLevelRepo, StoreRepository storeRepo,
                                  StoreLevelRepository storeLevelRepo, ProductRepository productRepo, CategoryRepository categoryRepo,
                                  StyleRepository styleRepo, StyleValueRepository styleValueRepo, CommissionRepository commissionRepo,
                                  VoucherRepository voucherRepo, DeliveryRepository deliveryRepo, TransactionRepository transactionRepo,
                                  OrderRepository orderRepo, RoleRepository roleRepo, OrderService orderService,
                                  ShipperService shipperService, NotifyService notifications) {
        this.userRepo = userRepo; this.userLevelRepo = userLevelRepo; this.storeRepo = storeRepo;
        this.storeLevelRepo = storeLevelRepo; this.productRepo = productRepo; this.categoryRepo = categoryRepo;
        this.styleRepo = styleRepo; this.styleValueRepo = styleValueRepo; this.commissionRepo = commissionRepo;
        this.voucherRepo = voucherRepo; this.deliveryRepo = deliveryRepo; this.transactionRepo = transactionRepo;
        this.orderRepo = orderRepo; this.roleRepo = roleRepo; this.orderService = orderService;
        this.shipperService = shipperService; this.notifications = notifications;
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
                .filter(o -> o.getCreatedAt() != null && !o.getCreatedAt().isBefore(since) && !o.getCreatedAt().isAfter(until))
                .toList();
        List<Order> deliveredOrders = filteredOrders.stream()
                .filter(o -> o.getStatus() == OrderStatus.DELIVERED)
                .toList();
        BigDecimal totalRevenue = deliveredOrders.stream()
                .filter(o -> o.getTotal() != null)
                .map(Order::getTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        Map<Long, BigDecimal> storeRevenue = new HashMap<>();
        Map<Long, Long> productSold = new HashMap<>();
        for (Order o : deliveredOrders) {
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
        stats.put("storeRevenue", storeRevenue);
        stats.put("productSold", productSold);
        stats.put("topStores", storeRepo.findAll().stream()
                .sorted(Comparator.comparing((Store s) -> storeRevenue.getOrDefault(s.getId(), BigDecimal.ZERO)).reversed())
                .limit(5).toList());
        stats.put("topProducts", productRepo.findAll().stream()
                .sorted(Comparator.comparingLong((Product p) -> productSold.getOrDefault(p.getId(), 0L)).reversed())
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
        boolean isAdmin = u.getRole() != null && u.getRole().getName() == RoleName.ADMIN;
        if (isAdmin && role.getName() != RoleName.ADMIN) {
            long admins = userRepo.findAll().stream()
                    .filter(x -> x.getRole() != null && x.getRole().getName() == RoleName.ADMIN).count();
            if (admins <= 1) throw new BusinessException("Không thể đổi vai trò của Quản trị viên cuối cùng.");
        }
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
        if (s.getOwner() != null) {
            notifications.create(s.getOwner().getId(), "Cập nhật trạng thái cửa hàng",
                    "Cửa hàng " + s.getName() + " đã chuyển sang trạng thái " + status,
                    "/vendor?storeId=" + s.getId());
        }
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
    public List<User> listManagers() {
        return userRepo.findByRoleNameAndEnabledTrueAndLockedFalseOrderByFullName(RoleName.MANAGER);
    }

    @Override
    @Transactional
    public void assignStoreManager(Long storeId, Long managerId) {
        Store store = storeRepo.findById(storeId).orElseThrow(() -> new NotFoundException("Không tìm thấy cửa hàng"));
        store.setManager(listManagers().stream().filter(user -> user.getId().equals(managerId)).findFirst()
                .orElseThrow(() -> new BusinessException("Tài khoản được chọn không phải Manager đang hoạt động")));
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
        notifyProductStatus(p, status);
    }

    private void notifyProductStatus(Product p, ProductStatus status) {
        if (p.getStore() == null || p.getStore().getOwner() == null) return;
        notifications.create(p.getStore().getOwner().getId(), "Cập nhật trạng thái sản phẩm",
                "Sản phẩm " + p.getName() + " đã chuyển sang trạng thái " + status,
                "/vendor/products?storeId=" + p.getStore().getId());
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
    @Transactional
    public void updateCommission(Long commissionId, BigDecimal ratePercent) {
        if (ratePercent == null || ratePercent.compareTo(BigDecimal.ZERO) < 0 || ratePercent.compareTo(new BigDecimal("100")) > 0) {
            throw new BusinessException("Tỷ lệ hoa hồng phải nằm trong khoảng 0 - 100%.");
        }
        Commission c = commissionRepo.findById(commissionId).orElseThrow(() -> new NotFoundException("Không tìm thấy gói hoa hồng"));
        c.setRatePercent(ratePercent);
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
        if (discountType != DiscountType.PERCENT && (discountValue == null || discountValue.compareTo(BigDecimal.ZERO) <= 0)) {
            throw new BusinessException("Giá trị giảm phải lớn hơn 0.");
        }
        if (maxDiscount != null && maxDiscount.compareTo(BigDecimal.ZERO) < 0) {
            throw new BusinessException("Mức giảm tối đa không được âm.");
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
        return transactionRepo.findAll(Sort.by(Sort.Direction.DESC, "id")).stream()
                .filter(t -> type == null || type.isBlank() || type.equalsIgnoreCase(t.getType()))
                .filter(t -> status == null || status.isBlank() || status.equalsIgnoreCase(t.getStatus()))
                .toList();
    }

    @Override
    @Transactional
    public void approveWithdrawal(Long txId) {
        Transaction tx = lockPendingWithdrawal(txId);
        tx.setStatus("SUCCESS");
        notifyWithdrawal(tx, "Yêu cầu rút tiền đã được duyệt", "Yêu cầu rút tiền #" + txId + " đã được duyệt");
    }

    @Override
    @Transactional
    public void rejectWithdrawal(Long txId, String reason) {
        if (reason == null || reason.isBlank()) throw new BusinessException("Nhập lý do từ chối rút tiền");
        String normalized = reason.strip();
        if (normalized.length() > 200) throw new BusinessException("Lý do từ chối tối đa 200 ký tự");
        Transaction tx = lockPendingWithdrawal(txId);
        tx.setStatus("REJECTED");
        tx.setNote((tx.getNote() != null ? tx.getNote() + " | " : "") + "Từ chối: " + normalized);
        storeRepo.adjustWallet(tx.getStore().getId(), tx.getAmount());
        notifyWithdrawal(tx, "Yêu cầu rút tiền bị từ chối",
                "Yêu cầu rút tiền #" + txId + " bị từ chối: " + normalized + ". Số tiền đã trở lại ví");
    }

    @Override
    @Transactional
    public void confirmRefund(Long txId) {
        Transaction tx = transactionRepo.lockById(txId).orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        if (!"REFUND".equals(tx.getType())) throw new BusinessException("Giao dịch này không phải hoàn tiền.");
        if (!"PENDING".equals(tx.getStatus())) throw new BusinessException("Giao dịch hoàn tiền đã được xử lý trước đó.");
        tx.setStatus("SUCCESS");
        tx.setNote((tx.getNote() != null ? tx.getNote() + " | " : "") + "Đã đối soát hoàn tiền");
        transactionRepo.save(tx);
        if (tx.getOrder() != null && tx.getOrder().getUser() != null) {
            notifications.create(tx.getOrder().getUser().getId(), "Hoàn tiền đã được xác nhận",
                    "Giao dịch hoàn tiền #" + txId + " của đơn #" + tx.getOrder().getId() + " đã được đối soát",
                    "/user/orders/" + tx.getOrder().getId());
        }
    }

    private Transaction lockPendingWithdrawal(Long txId) {
        Transaction tx = transactionRepo.lockById(txId).orElseThrow(() -> new NotFoundException("Không tìm thấy giao dịch"));
        if (!"WITHDRAW".equals(tx.getType())) {
            throw new BusinessException("Giao dịch này không phải yêu cầu rút tiền.");
        }
        if (!"PENDING".equals(tx.getStatus())) {
            throw new BusinessException("Yêu cầu rút tiền đã được xử lý trước đó.");
        }
        return tx;
    }

    private void notifyWithdrawal(Transaction tx, String title, String content) {
        Store store = tx.getStore();
        notifications.create(store.getOwner().getId(), title, content, "/vendor/wallet?storeId=" + store.getId());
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
        notifyProductStatus(p, status);
    }

    @Override
    @Transactional
    public void assignOrderToShipper(Long managerId, Long orderId, Long shipperId, String note) {
        Order order = orderRepo.lockById(orderId).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        if (order.getStore().getManager() == null || !order.getStore().getManager().getId().equals(managerId)) {
            throw new BusinessException("Bạn không có quyền phân công đơn hàng của cửa hàng ngoài phạm vi quản lý.");
        }
        if (order.getStatus() == OrderStatus.RETURN_REFUND) orderService.redeliver(orderId);
        shipperService.assign(order, shipperId, note);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> listShippers() {
        return userRepo.findByRoleNameAndEnabledTrueAndLockedFalseOrderByFullName(RoleName.SHIPPER);
    }
}
