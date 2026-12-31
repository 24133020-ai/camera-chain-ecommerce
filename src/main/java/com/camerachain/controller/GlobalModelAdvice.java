package com.camerachain.controller;

import com.camerachain.dto.CurrentUser;
import com.camerachain.dto.MenuCategory;
import com.camerachain.repository.UserRepository;
import com.camerachain.security.AppUserDetails;
import com.camerachain.service.catalog.ProductQueryService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import java.util.List;

/** Dữ liệu dùng chung cho header/mega-menu của mọi trang. */
@ControllerAdvice(annotations = Controller.class)
public class GlobalModelAdvice {
    private final UserRepository users;
    private final ProductQueryService catalog;

    public GlobalModelAdvice(UserRepository users, ProductQueryService catalog) {
        this.users = users;
        this.catalog = catalog;
    }

    @ModelAttribute("currentUser")
    public CurrentUser currentUser(@AuthenticationPrincipal AppUserDetails me) {
        return me == null ? null : users.findCurrent(me.getId()).orElse(null);
    }

    @ModelAttribute("menuCategories")
    public List<MenuCategory> menuCategories() {
        return catalog.menuCategories();
    }
}
