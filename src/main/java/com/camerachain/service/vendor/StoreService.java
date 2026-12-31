package com.camerachain.service.vendor;

import com.camerachain.dto.vendor.VendorForms.Shop;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.FileStorageService;
import com.camerachain.service.NotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;

@Service
@Transactional(readOnly = true)
public class StoreService {
    private final StoreRepository stores;
    private final StoreStaffRepository staff;
    private final UserRepository users;
    private final RoleRepository roles;
    private final CommissionRepository commissions;
    private final FileStorageService files;

    public StoreService(StoreRepository stores, StoreStaffRepository staff, UserRepository users,
                        RoleRepository roles, CommissionRepository commissions, FileStorageService files) {
        this.stores = stores;
        this.staff = staff;
        this.users = users;
        this.roles = roles;
        this.commissions = commissions;
        this.files = files;
    }

    public List<Store> accessibleStores(Long userId) {
        var result = new LinkedHashMap<Long, Store>();
        stores.findByOwnerIdOrderById(userId).forEach(store -> result.put(store.getId(), store));
        staff.findByUserIdOrderByStoreId(userId).forEach(link -> result.putIfAbsent(link.getStore().getId(), link.getStore()));
        return List.copyOf(result.values());
    }

    public Store requireAccess(Long userId, Long storeId) {
        Store store = stores.findById(storeId).orElseThrow(StoreService::notFound);
        if (!isOwner(userId, store) && !staff.existsByStoreIdAndUserId(storeId, userId)) throw notFound();
        return store;
    }

    public Store requireOwner(Long userId, Long storeId) {
        Store store = stores.findById(storeId).orElseThrow(StoreService::notFound);
        if (!isOwner(userId, store)) throw notFound();
        return store;
    }

    public boolean isOwner(Long userId, Store store) {
        return store.getOwner().getId().equals(userId);
    }

    public List<Commission> commissionOptions() {
        return commissions.findAll().stream().filter(option -> option.isActive() && !option.isDeleted()).toList();
    }

    @Transactional
    public Store register(Long userId, Shop form) {
        User user = users.lockById(userId).orElseThrow(StoreService::notFound);
        allowVendorRole(user);
        Commission commission = commissionOptions().stream()
                .filter(option -> option.getId().equals(form.commissionId()))
                .findFirst().orElseThrow(() -> new BusinessException("Chọn gói hoa hồng đang hoạt động"));
        var store = new Store();
        store.setOwner(user);
        store.setCommission(commission);
        store.setStatus(StoreStatus.PENDING);
        saveDetails(store, form);
        setRole(user, RoleName.VENDOR);
        return stores.save(store);
    }

    @Transactional
    public void update(Long userId, Long storeId, Shop form) {
        Store store = requireOwner(userId, storeId);
        saveDetails(store, form);
        store.setOpen(Boolean.TRUE.equals(form.open()));
    }

    public List<StoreStaff> staffList(Long userId, Long storeId) {
        requireOwner(userId, storeId);
        return staff.findByStoreIdOrderById(storeId);
    }

    @Transactional
    public void addStaff(Long ownerId, Long storeId, String email) {
        Store store = requireOwner(ownerId, storeId);
        String normalized = email.strip().toLowerCase(Locale.ROOT);
        Long memberId = users.findByEmailIgnoreCase(normalized).map(User::getId)
                .orElseThrow(() -> new BusinessException("Không tìm thấy tài khoản nhân viên"));
        User member = users.lockById(memberId).orElseThrow(StoreService::notFound);
        allowVendorRole(member);
        if (isOwner(memberId, store) || !member.isEnabled() || member.isLocked()
                || staff.existsByStoreIdAndUserId(storeId, memberId)) {
            throw new BusinessException("Không thể thêm tài khoản này vào cửa hàng");
        }
        var link = new StoreStaff();
        link.setStore(store);
        link.setUser(member);
        staff.save(link);
        setRole(member, RoleName.VENDOR);
    }

    @Transactional
    public void removeStaff(Long ownerId, Long storeId, Long memberId) {
        requireOwner(ownerId, storeId);
        User member = users.lockById(memberId).orElseThrow(StoreService::notFound);
        StoreStaff link = staff.findByStoreIdAndUserId(storeId, memberId).orElseThrow(StoreService::notFound);
        staff.delete(link);
        staff.flush();
        if (member.getRole().getName() == RoleName.VENDOR && !staff.existsByUserId(memberId)
                && !stores.existsByOwnerId(memberId)) setRole(member, RoleName.USER);
    }

    private void saveDetails(Store store, Shop form) {
        store.setName(form.name().strip());
        store.setBio(form.bio() == null ? null : form.bio().strip());
        if (hasFile(form.avatar())) store.setAvatarUrl(files.upload(form.avatar(), "stores", false).url());
        if (hasFile(form.cover())) store.setCoverUrl(files.upload(form.cover(), "stores", false).url());
        if (Boolean.TRUE.equals(form.clearFeaturedImages())) store.setFeaturedImages(null);
        if (form.featuredImages() != null) {
            List<MultipartFile> images = form.featuredImages().stream().filter(StoreService::hasFile).toList();
            if (images.size() > 6) throw new BusinessException("Tối đa 6 ảnh nổi bật");
            if (!images.isEmpty()) {
                String urls = String.join("\n", images.stream().map(image -> files.upload(image, "stores", false).url()).toList());
                if (urls.length() > 4000) throw new BusinessException("Danh sách ảnh quá dài");
                store.setFeaturedImages(urls);
            }
        }
    }

    private static boolean hasFile(MultipartFile file) {
        return file != null && !file.isEmpty();
    }

    private void setRole(User user, RoleName role) {
        if (user.getRole().getName() != role) user.setRole(roles.findByName(role).orElseThrow());
    }

    private void allowVendorRole(User user) {
        RoleName current = user.getRole().getName();
        if (current != RoleName.USER && current != RoleName.VENDOR) {
            throw new BusinessException("Vai trò hiện tại không được đăng ký kênh bán hàng");
        }
    }

    private static NotFoundException notFound() {
        return new NotFoundException("Không tìm thấy cửa hàng hoặc thành viên");
    }
}
