package com.camerachain.controller.guest;

import com.camerachain.service.catalog.ProductQueryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class HomeController {
    private final ProductQueryService catalog;

    public HomeController(ProductQueryService catalog) { this.catalog = catalog; }

    @GetMapping("/")
    public String home(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("bestSellers", catalog.bestSellers(page));
        return "guest/home";
    }
}
