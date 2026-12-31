package com.camerachain.service.catalog;

import com.camerachain.dto.MenuCategory;
import com.camerachain.dto.SearchCriteria;
import com.camerachain.entity.*;
import org.springframework.data.domain.Page;
import java.util.List;

public interface ProductQueryService {
    Page<Product> bestSellers(int page);
    Page<Product> search(SearchCriteria criteria);
    Page<Product> top(String type, int page);
    Product getVisible(Long id);
    List<MenuCategory> menuCategories();
    List<Category> allCategories();
    Category getCategory(String slug);
    List<String> brands();
    List<String> lensMounts();
    List<Store> stores();
    Store getStore(Long id);
}
