package com.camerachain.controller.admin;

import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.ProductStatus;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.admin.AdminManageService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/manager")
public class ManagerController {

    private final AdminManageService adminService;

    public ManagerController(AdminManageService adminService) {
        this.adminService = adminService;
    }

    @GetMapping
    public String panel(@RequestParam(required = false) OrderStatus orderStatus,
                        @RequestParam(required = false) Long storeId,
                        @AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("stats", adminService.getDashboardStats("month", null, null));
        model.addAttribute("orders", adminService.listOrdersForManager(me.getId(), orderStatus, storeId));
        model.addAttribute("stores", adminService.listStoresForManager(me.getId()));
        model.addAttribute("selectedStoreId", storeId);
        model.addAttribute("shippers", adminService.listShippers());
        model.addAttribute("products", adminService.listProductsForManager(me.getId(), ProductStatus.PENDING));
        return "admin/manager-panel";
    }

    @PostMapping("/orders/{id}/assign")
    public String assignShipper(@PathVariable Long id, @RequestParam Long shipperId,
                                @RequestParam(required = false) String note,
                                @AuthenticationPrincipal AppUserDetails me, RedirectAttributes ra) {
        adminService.assignOrderToShipper(me.getId(), id, shipperId, note);
        ra.addFlashAttribute("success", "Đã phân công đơn hàng cho Shipper.");
        return "redirect:/manager";
    }

    @PostMapping("/products/{id}/status")
    public String approveProduct(@PathVariable Long id, @RequestParam ProductStatus status,
                                 @AuthenticationPrincipal AppUserDetails me, RedirectAttributes ra) {
        adminService.updateProductStatusForManager(me.getId(), id, status);
        ra.addFlashAttribute("success", "Đã cập nhật kiểm duyệt sản phẩm.");
        return "redirect:/manager";
    }
}
