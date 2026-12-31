package com.camerachain.controller.guest;

import com.camerachain.dto.*;
import com.camerachain.security.AppUserDetails;
import com.camerachain.security.JwtCookieService;
import com.camerachain.service.BusinessException;
import com.camerachain.service.auth.AccountNotVerifiedException;
import com.camerachain.service.auth.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class AuthController {
    private final AuthService auth;
    private final JwtCookieService cookies;

    public AuthController(AuthService auth, JwtCookieService cookies) {
        this.auth = auth;
        this.cookies = cookies;
    }

    @GetMapping("/login")
    public String loginPage(@RequestParam(required = false) String next, Model model) {
        model.addAttribute("loginForm", new LoginForm());
        model.addAttribute("next", next);
        return "auth/login";
    }

    @PostMapping("/login")
    public String login(@Valid @ModelAttribute("loginForm") LoginForm form, BindingResult result,
                        @RequestParam(required = false) String next, Model model,
                        HttpServletRequest request, HttpServletResponse response, RedirectAttributes flash) {
        model.addAttribute("next", next);
        if (result.hasErrors()) return "auth/login";
        try {
            AppUserDetails user = auth.authenticate(form.getEmail(), form.getPassword());
            cookies.write(request, response, user);
        } catch (AccountNotVerifiedException e) {
            flash.addFlashAttribute("error", e.getMessage());
            flash.addAttribute("email", form.getEmail());
            return "redirect:/verify-otp";
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            return "auth/login";
        }
        // Chỉ cho chuyển hướng tới đường dẫn nội bộ
        boolean safe = next != null && next.startsWith("/") && !next.startsWith("//") && !next.contains("\\");
        return "redirect:" + (safe ? next : "/");
    }

    @GetMapping("/register")
    public String registerPage(Model model) {
        model.addAttribute("registerForm", new RegisterForm());
        return "auth/register";
    }

    @PostMapping("/register")
    public String register(@Valid @ModelAttribute("registerForm") RegisterForm form, BindingResult result,
                           Model model, RedirectAttributes flash) {
        if (!result.hasFieldErrors("password") && !form.getPassword().equals(form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "Mật khẩu nhập lại không khớp");
        }
        if (result.hasErrors()) return "auth/register";
        try {
            auth.register(form);
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            return "auth/register";
        }
        flash.addFlashAttribute("success", "Đã gửi mã OTP tới email của bạn.");
        flash.addAttribute("email", form.getEmail());
        return "redirect:/verify-otp";
    }

    @GetMapping("/verify-otp")
    public String otpPage(@RequestParam(defaultValue = "") String email, Model model) {
        OtpForm form = new OtpForm();
        form.setEmail(email);
        model.addAttribute("otpForm", form);
        return "auth/otp";
    }

    @PostMapping("/verify-otp")
    public String verify(@Valid @ModelAttribute("otpForm") OtpForm form, BindingResult result,
                         Model model, RedirectAttributes flash) {
        if (result.hasErrors()) return "auth/otp";
        try {
            auth.verifyRegistration(form.getEmail(), form.getOtp());
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            return "auth/otp";
        }
        flash.addFlashAttribute("success", "Kích hoạt thành công. Mời bạn đăng nhập.");
        return "redirect:/login";
    }

    @PostMapping("/resend-otp")
    public String resend(@RequestParam String email, RedirectAttributes flash) {
        flash.addAttribute("email", email);
        try {
            auth.resendRegistrationOtp(email);
            flash.addFlashAttribute("success", "Nếu tài khoản chưa kích hoạt, mã OTP mới đã được gửi.");
        } catch (BusinessException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/verify-otp";
    }

    @GetMapping("/forgot-password")
    public String forgotPage(Model model) {
        model.addAttribute("forgotForm", new ForgotForm());
        return "auth/forgot-password";
    }

    @PostMapping("/forgot-password")
    public String forgot(@Valid @ModelAttribute("forgotForm") ForgotForm form, BindingResult result,
                         RedirectAttributes flash) {
        if (result.hasErrors()) return "auth/forgot-password";
        auth.requestPasswordReset(form.getEmail());
        flash.addFlashAttribute("success", "Nếu email tồn tại, mã OTP đã được gửi tới hộp thư của bạn.");
        flash.addAttribute("email", form.getEmail());
        return "redirect:/reset-password";
    }

    @GetMapping("/reset-password")
    public String resetPage(@RequestParam(defaultValue = "") String email, Model model) {
        ResetForm form = new ResetForm();
        form.setEmail(email);
        model.addAttribute("resetForm", form);
        return "auth/reset-password";
    }

    @PostMapping("/reset-password")
    public String reset(@Valid @ModelAttribute("resetForm") ResetForm form, BindingResult result,
                        Model model, RedirectAttributes flash) {
        if (!result.hasFieldErrors("password") && !form.getPassword().equals(form.getConfirmPassword())) {
            result.rejectValue("confirmPassword", "mismatch", "Mật khẩu nhập lại không khớp");
        }
        if (result.hasErrors()) return "auth/reset-password";
        try {
            auth.resetPassword(form);
        } catch (BusinessException e) {
            model.addAttribute("error", e.getMessage());
            return "auth/reset-password";
        }
        flash.addFlashAttribute("success", "Đặt lại mật khẩu thành công. Mời bạn đăng nhập.");
        return "redirect:/login";
    }
}
