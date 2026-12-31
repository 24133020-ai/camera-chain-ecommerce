package com.camerachain.controller.user;

import com.camerachain.dto.ReviewForm;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.BusinessException;
import com.camerachain.service.catalog.ReviewService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class ReviewController {
    private final ReviewService reviews;

    public ReviewController(ReviewService reviews) { this.reviews = reviews; }

    @PostMapping("/user/reviews")
    public String create(@AuthenticationPrincipal AppUserDetails me,
                         @Valid @ModelAttribute ReviewForm form, BindingResult result, RedirectAttributes flash) {
        if (result.hasErrors()) {
            throw new BusinessException(result.getAllErrors().get(0).getDefaultMessage());
        }
        Long productId = reviews.create(me.getId(), form);
        flash.addFlashAttribute("success", "Cảm ơn bạn đã đánh giá!");
        return "redirect:/products/" + productId;
    }
}
