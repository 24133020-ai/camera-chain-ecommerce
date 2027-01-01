package com.camerachain.controller.vendor;

import com.camerachain.dto.vendor.VendorForms.*;
import com.camerachain.entity.*;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.vendor.*;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;

@Controller
@RequestMapping("/vendor")
public class VendorController {
    private final StoreService stores;
    private final VendorProductService products;
    private final VendorOrderService orders;
    private final VendorFinanceService finance;

    public VendorController(StoreService stores, VendorProductService products, VendorOrderService orders,
                            VendorFinanceService finance) {
        this.stores = stores;
        this.products = products;
        this.orders = orders;
        this.finance = finance;
    }

    @GetMapping("/register")
    public String register(Model model) {
        model.addAttribute("commissions", stores.commissionOptions());
        return "vendor/register";
    }

    @PostMapping("/register")
    public String register(@AuthenticationPrincipal AppUserDetails me, @Valid @ModelAttribute("shopForm") Shop form,
                           BindingResult errors, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("error", shopFormError(errors));
            return register(model);
        }
        try {
            Store store = stores.register(me.getId(), form);
            flash.addFlashAttribute("success", "Đã đăng ký cửa hàng. Bạn có thể chuẩn bị sản phẩm trong lúc chờ duyệt.");
            return redirect("", store.getId());
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return register(model);
        }
    }

    @GetMapping
    public String dashboard(@AuthenticationPrincipal AppUserDetails me, @RequestParam(required = false) Long storeId,
                            @RequestParam(defaultValue = "day") String period, Model model) {
        Store store = select(me, storeId, model);
        if (store == null) return "redirect:/vendor/register";
        if (!List.of("day", "month", "year").contains(period)) period = "day";
        if (stores.isOwner(me.getId(), store)) model.addAttribute("dashboard", finance.dashboard(me.getId(), store.getId(), period));
        model.addAttribute("period", period);
        return "vendor/dashboard";
    }

    @GetMapping("/stores")
    public String storeList(@AuthenticationPrincipal AppUserDetails me, Model model) {
        model.addAttribute("shops", stores.accessibleStores(me.getId()));
        return "vendor/stores";
    }

    @GetMapping("/stores/{storeId}")
    public String storeProfile(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId, Model model) {
        stores.requireOwner(me.getId(), storeId);
        select(me, storeId, model);
        return "vendor/store";
    }

    @PostMapping("/stores/{storeId}")
    public String updateStore(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId,
                              @Valid @ModelAttribute("shopForm") Shop form, BindingResult errors,
                              Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("error", shopFormError(errors));
            return storeProfile(me, storeId, model);
        }
        try {
            stores.update(me.getId(), storeId, form);
            flash.addFlashAttribute("success", "Đã lưu hồ sơ cửa hàng");
            return "redirect:/vendor/stores/" + storeId;
        } catch (BusinessException ex) {
            model.addAttribute("error", ex.getMessage());
            return storeProfile(me, storeId, model);
        }
    }

    @GetMapping("/stores/{storeId}/staff")
    public String staff(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId, Model model) {
        model.addAttribute("staff", stores.staffList(me.getId(), storeId));
        select(me, storeId, model);
        return "vendor/staff";
    }

    @PostMapping("/stores/{storeId}/staff")
    public String addStaff(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId,
                           @RequestParam String email, RedirectAttributes flash) {
        stores.addStaff(me.getId(), storeId, email);
        flash.addFlashAttribute("success", "Đã thêm nhân viên");
        return "redirect:/vendor/stores/" + storeId + "/staff";
    }

    @PostMapping("/stores/{storeId}/staff/{memberId}/remove")
    public String removeStaff(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long storeId,
                              @PathVariable Long memberId, RedirectAttributes flash) {
        stores.removeStaff(me.getId(), storeId, memberId);
        flash.addFlashAttribute("success", "Đã gỡ nhân viên");
        return "redirect:/vendor/stores/" + storeId + "/staff";
    }

    @GetMapping("/products")
    public String products(@AuthenticationPrincipal AppUserDetails me, @RequestParam(required = false) Long storeId,
                           @RequestParam(defaultValue = "0") int page, Model model) {
        Store store = select(me, storeId, model);
        if (store == null) return "redirect:/vendor/register";
        model.addAttribute("products", products.list(me.getId(), store.getId(), page(page)));
        return "vendor/products";
    }

    @GetMapping("/products/edit")
    public String productForm(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                              @RequestParam(required = false) Long productId, Model model) {
        select(me, storeId, model);
        Product product = productId == null ? new Product() : products.detail(me.getId(), storeId, productId);
        model.addAttribute("product", product);
        model.addAttribute("spec", product.getSpec() == null ? new ProductCameraSpec() : product.getSpec());
        model.addAttribute("categories", products.categories());
        model.addAttribute("styles", products.styles());
        model.addAttribute("types", ComponentType.values());
        model.addAttribute("mounts", VendorProductService.MOUNTS);
        model.addAttribute("sensors", VendorProductService.SENSORS);
        model.addAttribute("shoes", VendorProductService.SHOES);
        model.addAttribute("cardSlots", VendorProductService.CARD_SLOTS);
        return "vendor/product";
    }

    @PostMapping("/products/edit")
    public String saveProduct(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                              @RequestParam(required = false) Long productId, @Valid @ModelAttribute ProductEdit form,
                              BindingResult errors, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("error", formError(errors));
            return productForm(me, storeId, productId, model);
        }
        products.save(me.getId(), storeId, productId, form);
        flash.addFlashAttribute("success", "Đã lưu sản phẩm");
        return redirect("/products", storeId);
    }

    @PostMapping("/products/{id}/visibility")
    public String toggleProduct(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                                @PathVariable Long id, @RequestParam boolean active) {
        products.setActive(me.getId(), storeId, id, active);
        return redirect("/products", storeId);
    }

    @PostMapping("/products/{id}/images/{imageId}/remove")
    public String removeImage(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                              @PathVariable Long id, @PathVariable Long imageId) {
        products.removeImage(me.getId(), storeId, id, imageId);
        return redirect("/products/edit", storeId) + "&productId=" + id;
    }

    @GetMapping("/orders")
    public String orders(@AuthenticationPrincipal AppUserDetails me, @RequestParam(required = false) Long storeId,
                         @RequestParam(required = false) OrderStatus status, @RequestParam(defaultValue = "0") int page,
                         Model model) {
        Store store = select(me, storeId, model);
        if (store == null) return "redirect:/vendor/register";
        model.addAttribute("orders", orders.list(me.getId(), store.getId(), status, page(page)));
        model.addAttribute("statuses", OrderStatus.values());
        model.addAttribute("status", status);
        return "vendor/orders";
    }

    @GetMapping("/orders/{id}")
    public String order(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                        @PathVariable Long id, Model model) {
        select(me, storeId, model);
        model.addAttribute("order", orders.detail(me.getId(), storeId, id));
        model.addAttribute("assignment", orders.assignment(me.getId(), storeId, id).orElse(null));
        model.addAttribute("shippers", orders.availableShippers(me.getId(), storeId));
        return "vendor/order";
    }

    @PostMapping("/orders/{id}/confirm")
    public String confirm(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId, @PathVariable Long id) {
        orders.confirm(me.getId(), storeId, id);
        return redirect("/orders/" + id, storeId);
    }

    @PostMapping("/orders/{id}/cancel")
    public String cancel(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId, @PathVariable Long id,
                         @RequestParam String note) {
        orders.cancel(me.getId(), storeId, id, note);
        return redirect("/orders/" + id, storeId);
    }

    @PostMapping("/orders/{id}/return")
    public String decideReturn(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                               @PathVariable Long id, @RequestParam boolean accept) {
        orders.decideReturn(me.getId(), storeId, id, accept);
        return redirect("/orders/" + id, storeId);
    }

    @PostMapping("/orders/{id}/assign")
    public String assign(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId, @PathVariable Long id,
                         @RequestParam Long shipperId) {
        orders.assign(me.getId(), storeId, id, shipperId);
        return redirect("/orders/" + id, storeId);
    }

    @GetMapping("/vouchers")
    public String vouchers(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                           @RequestParam(required = false) Long voucherId, Model model) {
        stores.requireOwner(me.getId(), storeId);
        select(me, storeId, model);
        model.addAttribute("vouchers", finance.vouchers(me.getId(), storeId));
        model.addAttribute("voucher", voucherId == null ? new Voucher() : finance.voucher(me.getId(), storeId, voucherId));
        model.addAttribute("types", DiscountType.values());
        return "vendor/vouchers";
    }

    @PostMapping("/vouchers")
    public String saveVoucher(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                              @RequestParam(required = false) Long voucherId, @Valid @ModelAttribute VoucherEdit form,
                              BindingResult errors, Model model, RedirectAttributes flash) {
        if (errors.hasErrors()) {
            model.addAttribute("error", formError(errors));
            return vouchers(me, storeId, voucherId, model);
        }
        finance.saveVoucher(me.getId(), storeId, voucherId, form);
        flash.addFlashAttribute("success", "Đã lưu mã giảm giá");
        return redirect("/vouchers", storeId);
    }

    @PostMapping("/vouchers/{id}/visibility")
    public String toggleVoucher(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                                @PathVariable Long id, @RequestParam boolean active) {
        finance.setVoucherActive(me.getId(), storeId, id, active);
        return redirect("/vouchers", storeId);
    }

    @GetMapping("/wallet")
    public String wallet(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                         @RequestParam(defaultValue = "0") int page, Model model) {
        stores.requireOwner(me.getId(), storeId);
        select(me, storeId, model);
        model.addAttribute("transactions", finance.wallet(me.getId(), storeId, page(page)));
        model.addAttribute("pendingWithdrawals", finance.pendingWithdrawals(me.getId(), storeId));
        return "vendor/wallet";
    }

    @PostMapping("/wallet/withdraw")
    public String withdraw(@AuthenticationPrincipal AppUserDetails me, @RequestParam Long storeId,
                           @Valid @ModelAttribute Withdrawal form, BindingResult errors, RedirectAttributes flash) {
        validateForm(errors);
        finance.withdraw(me.getId(), storeId, form);
        flash.addFlashAttribute("success", "Đã gửi yêu cầu rút tiền");
        return redirect("/wallet", storeId);
    }

    private Store select(AppUserDetails me, Long storeId, Model model) {
        List<Store> shops = stores.accessibleStores(me.getId());
        Store store = storeId == null ? shops.stream().findFirst().orElse(null) : stores.requireAccess(me.getId(), storeId);
        model.addAttribute("shops", shops);
        model.addAttribute("shop", store);
        model.addAttribute("shopOwner", store != null && stores.isOwner(me.getId(), store));
        return store;
    }

    private PageRequest page(int index) {
        return PageRequest.of(Math.max(0, Math.min(index, 100_000)), 20);
    }

    private void validateForm(BindingResult errors) {
        if (errors.hasErrors()) throw new BusinessException(formError(errors));
    }

    private String formError(BindingResult errors) {
        var field = errors.getFieldError();
        return field == null ? "Dữ liệu biểu mẫu không hợp lệ" : "Kiểm tra trường " + field.getField();
    }

    private String shopFormError(BindingResult errors) {
        var field = errors.getFieldError();
        if (field == null) return "Thông tin cửa hàng không hợp lệ";
        return switch (field.getField()) {
            case "name" -> "Tên cửa hàng phải có từ 1 đến 150 ký tự";
            case "bio" -> "Giới thiệu cửa hàng tối đa 1000 ký tự";
            case "commissionId" -> "Vui lòng chọn gói hoa hồng hợp lệ";
            default -> "Vui lòng kiểm tra lại thông tin cửa hàng";
        };
    }

    private String redirect(String path, Long storeId) {
        return "redirect:/vendor" + path + "?storeId=" + storeId;
    }
}
