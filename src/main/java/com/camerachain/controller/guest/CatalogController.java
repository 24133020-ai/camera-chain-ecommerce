package com.camerachain.controller.guest;

import com.camerachain.dto.SearchCriteria;
import com.camerachain.entity.*;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.catalog.ProductQueryService;
import com.camerachain.service.catalog.ReviewService;
import com.camerachain.service.user.InteractionService;
import com.camerachain.service.user.ProfileService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;

@Controller
public class CatalogController {
    private final ProductQueryService catalog;
    private final ReviewService reviews;
    private final InteractionService interactions;
    private final ProfileService profiles;

    public CatalogController(ProductQueryService catalog, ReviewService reviews,
                             InteractionService interactions, ProfileService profiles) {
        this.catalog = catalog;
        this.reviews = reviews;
        this.interactions = interactions;
        this.profiles = profiles;
    }

    @GetMapping("/products")
    public String list(@ModelAttribute("criteria") SearchCriteria criteria, BindingResult binding, Model model) {
        return showList(criteria, "Tất cả sản phẩm", "/products", model);
    }

    @GetMapping("/category/{slug}")
    public String category(@PathVariable String slug, @ModelAttribute("criteria") SearchCriteria criteria, BindingResult binding, Model model) {
        Category category = catalog.getCategory(slug);
        criteria.setCategoryId(category.getId());
        return showList(criteria, category.getName(), "/category/" + slug, model);
    }

    private String showList(SearchCriteria criteria, String title, String path, Model model) {
        model.addAttribute("title", title);
        model.addAttribute("path", path);
        model.addAttribute("result", catalog.search(criteria));
        model.addAttribute("categories", catalog.allCategories());
        model.addAttribute("brands", catalog.brands());
        model.addAttribute("mounts", catalog.lensMounts());
        model.addAttribute("stores", catalog.stores());
        return "guest/product-list";
    }

    @GetMapping("/products/{id}")
    public String detail(@PathVariable Long id, @RequestParam(defaultValue = "0") int reviewPage,
                         @AuthenticationPrincipal AppUserDetails me, Model model) {
        Product product = catalog.getVisible(id);
        if (me != null) {
            interactions.recordView(me.getId(), id);
            model.addAttribute("favorite", interactions.isFavorite(me.getId(), id));
            model.addAttribute("reviewableItem", reviews.reviewableOrderItem(me.getId(), id));
        }
        model.addAttribute("product", product);
        model.addAttribute("reviews", reviews.forProduct(id, reviewPage));
        return "guest/product-detail";
    }

    @GetMapping("/stores")
    public String stores(Model model) {
        model.addAttribute("stores", catalog.stores());
        return "guest/stores";
    }

    @GetMapping("/stores/{id}")
    public String store(@PathVariable Long id, @RequestParam(defaultValue = "0") int page,
                        @AuthenticationPrincipal AppUserDetails me, Model model) {
        Store store = catalog.getStore(id);
        SearchCriteria criteria = new SearchCriteria();
        criteria.setStoreId(id);
        criteria.setPage(page);
        model.addAttribute("store", store);
        model.addAttribute("result", catalog.search(criteria));
        model.addAttribute("followers", interactions.followerCount(id));
        model.addAttribute("following", me != null && interactions.isFollowing(me.getId(), id));
        return "guest/store";
    }

    /** Thông tin cơ bản của người dùng (không lộ email, số điện thoại). */
    @GetMapping("/users/{id}")
    public String publicUser(@PathVariable Long id, Model model) {
        model.addAttribute("profile", profiles.getPublicUser(id));
        return "guest/user-public";
    }
}
