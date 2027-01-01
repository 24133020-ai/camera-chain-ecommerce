package com.camerachain.controller.gear;

import com.camerachain.dto.GearBuildRequest;
import com.camerachain.dto.GearCompatibilityResult;
import com.camerachain.entity.ComponentType;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.gear.CompatibilityService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/gear-builder")
public class GearBuilderController {

    private final CompatibilityService compatibilityService;

    public GearBuilderController(CompatibilityService compatibilityService) {
        this.compatibilityService = compatibilityService;
    }

    @GetMapping
    public String builderPage(@ModelAttribute("req") GearBuildRequest req,
                              @AuthenticationPrincipal AppUserDetails me,
                              Model model) {
        GearCompatibilityResult result = compatibilityService.evaluate(req);
        var bodies = compatibilityService.listByType(ComponentType.BODY);
        var lenses = compatibilityService.listByType(ComponentType.LENS);
        var adapters = compatibilityService.listByType(ComponentType.ADAPTER);
        var flashes = compatibilityService.listByType(ComponentType.FLASH);
        var filters = compatibilityService.listByType(ComponentType.FILTER);
        var accessories = compatibilityService.listByType(ComponentType.ACCESSORY);
        model.addAttribute("bodies", bodies);
        model.addAttribute("lenses", lenses);
        model.addAttribute("adapters", adapters);
        model.addAttribute("flashes", flashes);
        model.addAttribute("filters", filters);
        model.addAttribute("accessories", accessories);
        model.addAttribute("selBody", findSelected(bodies, req.getBodyId()));
        model.addAttribute("selLens", findSelected(lenses, req.getLensId()));
        model.addAttribute("selAdapter", findSelected(adapters, req.getAdapterId()));
        model.addAttribute("selFlash", findSelected(flashes, req.getFlashId()));
        model.addAttribute("selFilter", findSelected(filters, req.getFilterId()));
        model.addAttribute("selAccessory", findSelected(accessories, req.getAccessoryId()));
        model.addAttribute("result", result);
        if (me != null) {
            model.addAttribute("savedBuilds", compatibilityService.getUserBuilds(me.getId()));
        }
        return "cart/gear-builder";
    }

    @GetMapping("/load/{id}")
    public String loadSavedBuild(@AuthenticationPrincipal AppUserDetails me,
                                 @PathVariable Long id,
                                 RedirectAttributes ra) {
        if (me == null) {
            return "redirect:/login?next=/gear-builder";
        }
        return compatibilityService.getUserBuilds(me.getId()).stream()
                .filter(b -> b.getId().equals(id))
                .findFirst()
                .map(b -> {
                    GearBuildRequest r = new GearBuildRequest();
                    b.getItems().forEach(it -> {
                        Long pid = it.getProduct().getId();
                        switch (it.getSlot()) {
                            case BODY -> r.setBodyId(pid);
                            case LENS -> r.setLensId(pid);
                            case ADAPTER -> r.setAdapterId(pid);
                            case FLASH -> r.setFlashId(pid);
                            case FILTER -> r.setFilterId(pid);
                            case ACCESSORY -> r.setAccessoryId(pid);
                        }
                    });
                    ra.addFlashAttribute("success", "Đã nạp lại cấu hình: " + b.getName());
                    return redirectWithParams(r);
                })
                .orElseGet(() -> {
                    ra.addFlashAttribute("error", "Không tìm thấy cấu hình đã lưu.");
                    return "redirect:/gear-builder";
                });
    }

    @PostMapping("/save")
    public String saveBuild(@AuthenticationPrincipal AppUserDetails me,
                            @ModelAttribute GearBuildRequest req,
                            RedirectAttributes ra) {
        if (me == null) {
            return "redirect:/login?next=/gear-builder";
        }
        try {
            compatibilityService.saveBuild(me.getId(), req);
            ra.addFlashAttribute("success", "Đã lưu cấu hình Gear thành công!");
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
        }
        return redirectWithParams(req);
    }

    @PostMapping("/add-to-cart")
    public String addAllToCart(@AuthenticationPrincipal AppUserDetails me,
                               @ModelAttribute GearBuildRequest req,
                               RedirectAttributes ra) {
        if (me == null) {
            return "redirect:/login?next=/gear-builder";
        }
        try {
            int count = compatibilityService.addBuildToCart(me.getId(), req);
            ra.addFlashAttribute("success", "Đã thêm " + count + " thiết bị trong bộ Gear vào giỏ hàng!");
            return "redirect:/cart";
        } catch (BusinessException ex) {
            ra.addFlashAttribute("error", ex.getMessage());
            return redirectWithParams(req);
        }
    }

    private com.camerachain.entity.ProductCameraSpec findSelected(java.util.List<com.camerachain.entity.ProductCameraSpec> list, Long id) {
        if (id == null) return null;
        return list.stream().filter(s -> id.equals(s.getProduct().getId())).findFirst().orElse(null);
    }

    private String redirectWithParams(GearBuildRequest r) {
        StringBuilder sb = new StringBuilder("redirect:/gear-builder?");
        if (r.getBodyId() != null) sb.append("bodyId=").append(r.getBodyId()).append('&');
        if (r.getLensId() != null) sb.append("lensId=").append(r.getLensId()).append('&');
        if (r.getAdapterId() != null) sb.append("adapterId=").append(r.getAdapterId()).append('&');
        if (r.getFlashId() != null) sb.append("flashId=").append(r.getFlashId()).append('&');
        if (r.getFilterId() != null) sb.append("filterId=").append(r.getFilterId()).append('&');
        if (r.getAccessoryId() != null) sb.append("accessoryId=").append(r.getAccessoryId()).append('&');
        return sb.toString();
    }
}
