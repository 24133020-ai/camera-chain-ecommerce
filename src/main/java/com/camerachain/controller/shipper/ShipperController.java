package com.camerachain.controller.shipper;

import com.camerachain.entity.OrderStatus;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.shipper.ShipperService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/shipper")
public class ShipperController {

    private final ShipperService shipperService;

    public ShipperController(ShipperService shipperService) {
        this.shipperService = shipperService;
    }

    @GetMapping
    public String orders(@RequestParam(defaultValue = "month") String period,
                         @AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("assignments", shipperService.listAssignedOrders(me.getId()));
        model.addAttribute("stats", shipperService.getShipperStats(me.getId(), period));
        return "shipper/shipper-orders";
    }

    @PostMapping("/assignments/{id}/status")
    public String updateStatus(@PathVariable Long id, @RequestParam OrderStatus status,
                               @RequestParam(required = false) String note,
                               @AuthenticationPrincipal AppUserDetails me, RedirectAttributes ra) {
        shipperService.updateDeliveryStatus(id, me.getId(), status, note);
        ra.addFlashAttribute("success", "Đã cập nhật trạng thái giao hàng.");
        return "redirect:/shipper";
    }
}
