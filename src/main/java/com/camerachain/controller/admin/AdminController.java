package com.camerachain.controller.admin;

import com.camerachain.entity.*;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.admin.AdminManageService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import java.math.BigDecimal;
import java.time.LocalDate;

@Controller
@RequestMapping("/admin")
public class AdminController {

    private final AdminManageService adminService;

    public AdminController(AdminManageService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public String dashboard(@RequestParam(defaultValue = "month") String period,
                            @RequestParam(required = false) LocalDate fromDate,
                            @RequestParam(required = false) LocalDate toDate,
                            @RequestParam(required = false) String txType,
                            @RequestParam(required = false) String txStatus, Model model) {
        model.addAttribute("stats", adminService.getDashboardStats(period, fromDate, toDate));
        model.addAttribute("transactions", adminService.listTransactions(txType, txStatus));
        model.addAttribute("txType", txType);
        model.addAttribute("txStatus", txStatus);
        return "admin/admin-dashboard";
    }

    @PostMapping("/transactions/{id}/approve")
    public String approveWithdrawal(@PathVariable Long id, RedirectAttributes ra) {
        adminService.approveWithdrawal(id);
        ra.addFlashAttribute("success", "Đã duyệt yêu cầu rút tiền.");
        return "redirect:/admin";
    }

    @PostMapping("/transactions/{id}/reject")
    public String rejectWithdrawal(@PathVariable Long id, @RequestParam String reason, RedirectAttributes ra) {
        adminService.rejectWithdrawal(id, reason);
        ra.addFlashAttribute("success", "Đã từ chối yêu cầu rút tiền và hoàn lại số dư ví.");
        return "redirect:/admin";
    }

    @PostMapping("/transactions/{id}/refund")
    public String confirmRefund(@PathVariable Long id, RedirectAttributes ra) {
        adminService.confirmRefund(id);
        ra.addFlashAttribute("success", "Đã xác nhận đối soát hoàn tiền.");
        return "redirect:/admin";
    }

    @GetMapping("/users")
    public String users(@RequestParam(required = false) String keyword, Model model) {
        model.addAttribute("users", adminService.listUsers(keyword));
        model.addAttribute("userLevels", adminService.listUserLevels());
        model.addAttribute("roles", adminService.listRoles());
        model.addAttribute("keyword", keyword);
        return "admin/users";
    }

    @PostMapping("/users/{id}/toggle")
    public String toggleUser(@PathVariable Long id, RedirectAttributes ra) {
        adminService.toggleUserActive(id);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái tài khoản.");
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/level")
    public String updateUserLevel(@PathVariable Long id, @RequestParam Long levelId, RedirectAttributes ra) {
        adminService.updateUserLevel(id, levelId);
        ra.addFlashAttribute("success", "Đã cập nhật cấp độ người dùng.");
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/role")
    public String updateUserRole(@PathVariable Long id, @RequestParam Long roleId,
                                 @AuthenticationPrincipal AppUserDetails me, RedirectAttributes ra) {
        adminService.updateUserRole(me != null ? me.getId() : null, id, roleId);
        ra.addFlashAttribute("success", "Đã cập nhật vai trò người dùng.");
        return "redirect:/admin/users";
    }

    @GetMapping("/stores")
    public String stores(@RequestParam(required = false) StoreStatus status, Model model) {
        model.addAttribute("stores", adminService.listStores(status));
        model.addAttribute("storeLevels", adminService.listStoreLevels());
        model.addAttribute("managers", adminService.listManagers());
        model.addAttribute("selectedStatus", status);
        return "admin/stores";
    }

    @PostMapping("/stores/{id}/status")
    public String updateStoreStatus(@PathVariable Long id, @RequestParam StoreStatus status, RedirectAttributes ra) {
        adminService.updateStoreStatus(id, status);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái cửa hàng.");
        return "redirect:/admin/stores";
    }

    @PostMapping("/stores/{id}/level")
    public String updateStoreLevel(@PathVariable Long id, @RequestParam Long levelId, RedirectAttributes ra) {
        adminService.updateStoreLevel(id, levelId);
        ra.addFlashAttribute("success", "Đã cập nhật cấp độ cửa hàng.");
        return "redirect:/admin/stores";
    }

    @PostMapping("/stores/{id}/manager")
    public String assignStoreManager(@PathVariable Long id, @RequestParam Long managerId, RedirectAttributes ra) {
        adminService.assignStoreManager(id, managerId);
        ra.addFlashAttribute("success", "Đã gán Manager cho cửa hàng.");
        return "redirect:/admin/stores";
    }

    @GetMapping("/products")
    public String products(@RequestParam(required = false) ProductStatus status, Model model) {
        model.addAttribute("products", adminService.listProducts(status));
        model.addAttribute("selectedStatus", status);
        return "admin/products";
    }

    @PostMapping("/products/{id}/status")
    public String updateProductStatus(@PathVariable Long id, @RequestParam ProductStatus status, RedirectAttributes ra) {
        adminService.updateProductStatus(id, status);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái sản phẩm.");
        return "redirect:/admin/products";
    }

    @GetMapping("/categories")
    public String categories(Model model) {
        model.addAttribute("categories", adminService.listAllCategories());
        model.addAttribute("styles", adminService.listAllStyles());
        return "admin/categories";
    }

    @PostMapping("/categories")
    public String createCategory(@RequestParam String name, @RequestParam(required = false) String slug,
                                 @RequestParam(required = false) Long parentId, RedirectAttributes ra) {
        adminService.saveCategory(name, slug, parentId);
        ra.addFlashAttribute("success", "Đã thêm danh mục mới.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/categories/{id}/edit")
    public String updateCategory(@PathVariable Long id, @RequestParam String name,
                                 @RequestParam(required = false) String slug, RedirectAttributes ra) {
        adminService.updateCategory(id, name, slug);
        ra.addFlashAttribute("success", "Đã cập nhật danh mục.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/categories/{id}/toggle")
    public String toggleCategory(@PathVariable Long id, RedirectAttributes ra) {
        adminService.toggleCategoryActive(id);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái danh mục.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/styles")
    public String createStyle(@RequestParam String name, RedirectAttributes ra) {
        adminService.saveStyle(name);
        ra.addFlashAttribute("success", "Đã thêm thuộc tính mới.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/styles/{id}/values")
    public String createStyleValue(@PathVariable Long id, @RequestParam String value, RedirectAttributes ra) {
        adminService.saveStyleValue(id, value);
        ra.addFlashAttribute("success", "Đã thêm giá trị thuộc tính.");
        return "redirect:/admin/categories";
    }

    @PostMapping("/styles/{id}/toggle")
    public String toggleStyle(@PathVariable Long id, RedirectAttributes ra) {
        adminService.toggleStyleActive(id);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái thuộc tính.");
        return "redirect:/admin/categories";
    }

    @GetMapping("/system")
    public String systemConfig(Model model) {
        model.addAttribute("commissions", adminService.listCommissions());
        model.addAttribute("vouchers", adminService.listVouchers());
        model.addAttribute("deliveries", adminService.listDeliveries());
        model.addAttribute("userLevels", adminService.listUserLevels());
        model.addAttribute("storeLevels", adminService.listStoreLevels());
        return "admin/system";
    }

    @PostMapping("/user-levels")
    public String createUserLevel(@RequestParam String name, @RequestParam(defaultValue = "0") Integer minPoint,
                                  @RequestParam(defaultValue = "0") BigDecimal discountPercent, RedirectAttributes ra) {
        adminService.saveUserLevel(name, minPoint, discountPercent);
        ra.addFlashAttribute("success", "Đã thêm cấp độ người dùng.");
        return "redirect:/admin/system";
    }

    @PostMapping("/store-levels")
    public String createStoreLevel(@RequestParam String name, @RequestParam(defaultValue = "0") Integer minPoint,
                                   @RequestParam(defaultValue = "0") BigDecimal discountPercent, RedirectAttributes ra) {
        adminService.saveStoreLevel(name, minPoint, discountPercent);
        ra.addFlashAttribute("success", "Đã thêm cấp độ cửa hàng.");
        return "redirect:/admin/system";
    }

    @PostMapping("/commissions")
    public String createCommission(@RequestParam String name, @RequestParam BigDecimal ratePercent,
                                   @RequestParam(required = false) String description, RedirectAttributes ra) {
        adminService.saveCommission(name, ratePercent, description);
        ra.addFlashAttribute("success", "Đã thêm gói hoa hồng.");
        return "redirect:/admin/system";
    }

    @PostMapping("/commissions/{id}/rate")
    public String updateCommission(@PathVariable Long id, @RequestParam BigDecimal ratePercent, RedirectAttributes ra) {
        adminService.updateCommission(id, ratePercent);
        ra.addFlashAttribute("success", "Đã cập nhật tỷ lệ hoa hồng.");
        return "redirect:/admin/system";
    }

    @PostMapping("/vouchers")
    public String createVoucher(@RequestParam String code, @RequestParam DiscountType discountType,
                                @RequestParam BigDecimal discountValue, @RequestParam(required = false) BigDecimal minOrder,
                                @RequestParam(required = false) BigDecimal maxDiscount,
                                @RequestParam(required = false) Integer quantity, RedirectAttributes ra) {
        adminService.saveVoucher(code, discountType, discountValue, minOrder, maxDiscount, quantity);
        ra.addFlashAttribute("success", "Đã tạo voucher toàn sàn.");
        return "redirect:/admin/system";
    }

    @PostMapping("/vouchers/{id}/toggle")
    public String toggleVoucher(@PathVariable Long id, RedirectAttributes ra) {
        adminService.toggleVoucherActive(id);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái voucher.");
        return "redirect:/admin/system";
    }

    @PostMapping("/deliveries")
    public String createDelivery(@RequestParam String name, @RequestParam(required = false) String description,
                                 @RequestParam BigDecimal baseFee, RedirectAttributes ra) {
        adminService.saveDelivery(name, description, baseFee);
        ra.addFlashAttribute("success", "Đã thêm đơn vị vận chuyển.");
        return "redirect:/admin/system";
    }

    @PostMapping("/deliveries/{id}/edit")
    public String updateDelivery(@PathVariable Long id, @RequestParam String name,
                                 @RequestParam BigDecimal baseFee, RedirectAttributes ra) {
        adminService.updateDelivery(id, name, baseFee);
        ra.addFlashAttribute("success", "Đã cập nhật đơn vị vận chuyển.");
        return "redirect:/admin/system";
    }

    @PostMapping("/deliveries/{id}/toggle")
    public String toggleDelivery(@PathVariable Long id, RedirectAttributes ra) {
        adminService.toggleDeliveryActive(id);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái đơn vị vận chuyển.");
        return "redirect:/admin/system";
    }
}
