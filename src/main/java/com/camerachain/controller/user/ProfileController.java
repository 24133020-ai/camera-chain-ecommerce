package com.camerachain.controller.user;

import com.camerachain.dto.*;
import com.camerachain.entity.User;
import com.camerachain.entity.UserAddress;
import com.camerachain.security.AppUserDetails;
import com.camerachain.security.JwtCookieService;
import com.camerachain.service.BusinessException;
import com.camerachain.service.auth.AuthService;
import com.camerachain.service.user.InteractionService;
import com.camerachain.service.user.ProfileService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/user")
public class ProfileController {
    private final ProfileService profiles;
    private final InteractionService interactions;
    private final AuthService auth;
    private final JwtCookieService cookies;

    public ProfileController(ProfileService profiles, InteractionService interactions,
                             AuthService auth, JwtCookieService cookies) {
        this.profiles = profiles;
        this.interactions = interactions;
        this.auth = auth;
        this.cookies = cookies;
    }

    @GetMapping("/profile")
    public String profile(@AuthenticationPrincipal AppUserDetails me, Model model) {
        User user = profiles.getUser(me.getId());
        ProfileForm form = new ProfileForm();
        form.setFullName(user.getFullName());
        form.setPhone(user.getPhone());
        form.setBio(user.getBio());
        model.addAttribute("profileForm", form);
        return "user/profile";
    }

    @PostMapping("/profile")
    public String updateProfile(@AuthenticationPrincipal AppUserDetails me,
                                @Valid @ModelAttribute("profileForm") ProfileForm form, BindingResult result,
                                Model model, RedirectAttributes flash) {
        if (result.hasErrors()) return "user/profile";
        try {
            profiles.updateProfile(me.getId(), form);
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            return "user/profile";
        }
        flash.addFlashAttribute("success", "Đã cập nhật hồ sơ.");
        return "redirect:/user/profile";
    }

    @GetMapping("/password")
    public String passwordPage(Model model) {
        model.addAttribute("passwordForm", new ChangePasswordForm());
        return "user/change-password";
    }

    @PostMapping("/password")
    public String changePassword(@AuthenticationPrincipal AppUserDetails me,
                                 @Valid @ModelAttribute("passwordForm") ChangePasswordForm form, BindingResult result,
                                 Model model, HttpServletRequest request, HttpServletResponse response,
                                 RedirectAttributes flash) {
        if (!result.hasFieldErrors("password") && !form.getPassword().equals(form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "Mật khẩu nhập lại không khớp");
        }
        if (result.hasErrors()) return "user/change-password";
        try {
            cookies.write(request, response, auth.changePassword(me.getId(), form)); // cấp token mới
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            return "user/change-password";
        }
        flash.addFlashAttribute("success", "Đổi mật khẩu thành công.");
        return "redirect:/user/password";
    }

    @GetMapping("/addresses")
    public String addresses(@AuthenticationPrincipal AppUserDetails me,
                            @RequestParam(required = false) Long edit, Model model) {
        AddressForm form = new AddressForm();
        if (edit != null) {
            UserAddress a = profiles.getAddress(me.getId(), edit);
            form.setId(a.getId());
            form.setRecipientName(a.getRecipientName());
            form.setPhone(a.getPhone());
            form.setProvince(a.getProvince());
            form.setDistrict(a.getDistrict());
            form.setWard(a.getWard());
            form.setDetail(a.getDetail());
            form.setDefaultAddress(a.isDefaultAddress());
        }
        model.addAttribute("addressForm", form);
        model.addAttribute("addresses", profiles.addresses(me.getId()));
        return "user/addresses";
    }

    @PostMapping("/addresses")
    public String saveAddress(@AuthenticationPrincipal AppUserDetails me,
                              @Valid @ModelAttribute("addressForm") AddressForm form, BindingResult result,
                              Model model, RedirectAttributes flash) {
        if (result.hasErrors()) {
            model.addAttribute("addresses", profiles.addresses(me.getId()));
            return "user/addresses";
        }
        profiles.saveAddress(me.getId(), form);
        flash.addFlashAttribute("success", "Đã lưu địa chỉ.");
        return "redirect:/user/addresses";
    }

    @PostMapping("/addresses/{id}/delete")
    public String deleteAddress(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        profiles.deleteAddress(me.getId(), id);
        return "redirect:/user/addresses";
    }

    @PostMapping("/addresses/{id}/default")
    public String defaultAddress(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        profiles.setDefaultAddress(me.getId(), id);
        return "redirect:/user/addresses";
    }

    @GetMapping("/favorites")
    public String favorites(@AuthenticationPrincipal AppUserDetails me,
                            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("title", "Sản phẩm yêu thích");
        model.addAttribute("path", "/user/favorites");
        model.addAttribute("result", interactions.favorites(me.getId(), page));
        model.addAttribute("followedStores", interactions.followedStores(me.getId()));
        return "user/collection";
    }

    @GetMapping("/viewed")
    public String viewed(@AuthenticationPrincipal AppUserDetails me,
                         @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("title", "Sản phẩm đã xem");
        model.addAttribute("path", "/user/viewed");
        model.addAttribute("result", interactions.viewed(me.getId(), page));
        return "user/collection";
    }
}
