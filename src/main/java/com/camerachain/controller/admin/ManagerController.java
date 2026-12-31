package com.camerachain.controller.admin;

import com.camerachain.entity.OrderStatus;
import com.camerachain.entity.ProductStatus;
import com.camerachain.service.admin.AdminManageService;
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
                        @RequestParam(required = false) Long storeId, Model model) {
        model.addAttribute("stats", adminService.getDashboardStats("month", null, null));
        var orders = adminService.listOrdersForManager(orderStatus);
        if (storeId != null) {
            orders = orders.stream().filter(o -> o.getStore() != null && o.getStore().getId().equals(storeId)).toList();
        }
        model.addAttribute("orders", orders);
        model.addAttribute("stores", adminService.listStores(null));
        model.addAttribute("selectedStoreId", storeId);
        model.addAttribute("shippers", adminService.listShippers());
        model.addAttribute("products", adminService.listProducts(ProductStatus.PENDING));
        return "admin/manager-panel";
    }

    @PostMapping("/orders/{id}/assign")
    public String assignShipper(@PathVariable Long id, @RequestParam Long shipperId,
                                @RequestParam(required = false) String note, RedirectAttributes ra) {
        adminService.assignOrderToShipper(id, shipperId, note);
        ra.addFlashAttribute("success", "Đã phân công đơn hàng cho Shipper.");
        return "redirect:/manager";
    }

    @PostMapping("/products/{id}/status")
    public String approveProduct(@PathVariable Long id, @RequestParam ProductStatus status, RedirectAttributes ra) {
        adminService.updateProductStatus(id, status);
        ra.addFlashAttribute("success", "Đã cập nhật kiểm duyệt sản phẩm.");
        return "redirect:/manager";
    }
}
