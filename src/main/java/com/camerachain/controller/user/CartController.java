package com.camerachain.controller.user;

import com.camerachain.dto.CartStoreGroup;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.cart.CartService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.math.BigDecimal;
import java.util.List;

@Controller
@RequestMapping("/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public String viewCart(@AuthenticationPrincipal AppUserDetails me, Model model) {
        List<CartStoreGroup> groups = cartService.getGroupedCart(me.getId());
        BigDecimal selectedTotal = cartService.calculateSelectedSubtotal(me.getId());
        int selectedCount = cartService.getSelectedItems(me.getId()).size();
        model.addAttribute("groups", groups);
        model.addAttribute("selectedTotal", selectedTotal);
        model.addAttribute("selectedCount", selectedCount);
        return "cart/cart";
    }

    @GetMapping("/add")
    public String addToCartGet() {
        return "redirect:/cart";
    }

    @PostMapping("/add")
    public String addToCart(@AuthenticationPrincipal AppUserDetails me,
                            @RequestParam Long productId,
                            @RequestParam(required = false) Long styleValueId,
                            @RequestParam(defaultValue = "1") int quantity,
                            @RequestHeader(value = "Referer", required = false) String referer,
                            RedirectAttributes ra) {
        try {
            cartService.addItem(me.getId(), productId, styleValueId, quantity);
            ra.addFlashAttribute("success", "Đã thêm sản phẩm vào giỏ hàng!");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        if (referer != null && !referer.isBlank()) {
            return "redirect:" + referer;
        }
        return "redirect:/cart";
    }

    @PostMapping("/update")
    public String updateQuantity(@AuthenticationPrincipal AppUserDetails me,
                                 @RequestParam Long itemId,
                                 @RequestParam int quantity,
                                 RedirectAttributes ra) {
        try {
            cartService.updateQuantity(me.getId(), itemId, quantity);
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/cart";
    }

    @PostMapping("/toggle")
    public String toggleItem(@AuthenticationPrincipal AppUserDetails me,
                             @RequestParam Long itemId,
                             @RequestParam boolean selected) {
        cartService.toggleSelected(me.getId(), itemId, selected);
        return "redirect:/cart";
    }

    @PostMapping("/toggle-store")
    public String toggleStore(@AuthenticationPrincipal AppUserDetails me,
                              @RequestParam Long storeId,
                              @RequestParam boolean selected) {
        cartService.toggleStoreSelected(me.getId(), storeId, selected);
        return "redirect:/cart";
    }

    @PostMapping("/remove")
    public String removeItem(@AuthenticationPrincipal AppUserDetails me,
                             @RequestParam Long itemId,
                             RedirectAttributes ra) {
        cartService.removeItem(me.getId(), itemId);
        ra.addFlashAttribute("success", "Đã xóa sản phẩm khỏi giỏ hàng");
        return "redirect:/cart";
    }
}
