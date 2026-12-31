package com.camerachain.service.impl;

import com.camerachain.dto.MenuCategory;
import com.camerachain.dto.SearchCriteria;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.catalog.ProductQueryService;
import jakarta.persistence.criteria.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.ArrayList;
import java.util.List;

@Service
@Transactional(readOnly = true)
public class ProductQueryServiceImpl implements ProductQueryService {
    private static final int PAGE_SIZE = 12;
    private static final int TOP_LIMIT = 20;
    private static final int TOP_PAGE_SIZE = 8;

    private final ProductRepository products;
    private final CategoryRepository categories;
    private final StoreRepository stores;

    public ProductQueryServiceImpl(ProductRepository products, CategoryRepository categories, StoreRepository stores) {
        this.products = products;
        this.categories = categories;
        this.stores = stores;
    }

    /** Guest: sản phẩm đã bán TRÊN 10, sắp xếp theo số lượng bán giảm dần. */
    @Override
    public Page<Product> bestSellers(int page) {
        return products.findBestSellers(10, PageRequest.of(Math.max(page, 0), PAGE_SIZE));
    }

    @Override
    public Page<Product> search(SearchCriteria c) {
        Sort sort = switch (c.getSort() == null ? "" : c.getSort()) {
            case "price_asc" -> Sort.by("effectivePrice").ascending();
            case "price_desc" -> Sort.by("effectivePrice").descending();
            case "bestseller" -> Sort.by("soldCount").descending();
            case "rating" -> Sort.by("ratingAvg").descending();
            default -> Sort.by("createdAt").descending();
        };
        return products.findAll(filter(c), PageRequest.of(Math.max(c.getPage(), 0), PAGE_SIZE,
                sort.and(Sort.by("id").descending())));
    }

    /** Top 20: newest | bestseller | rating | favorite, chia trang 8 sản phẩm. */
    @Override
    public Page<Product> top(String type, int page) {
        Sort sort = switch (type == null ? "" : type) {
            case "bestseller" -> Sort.by(Sort.Direction.DESC, "soldCount");
            case "rating" -> Sort.by(Sort.Direction.DESC, "ratingAvg", "ratingCount");
            case "favorite" -> Sort.by(Sort.Direction.DESC, "favoriteCount");
            default -> Sort.by(Sort.Direction.DESC, "createdAt");
        };
        List<Product> top = products.findAll(filter(new SearchCriteria()),
                PageRequest.of(0, TOP_LIMIT, sort.and(Sort.by("id").descending()))).getContent();
        int safePage = Math.min(Math.max(page, 0), TOP_LIMIT);
        int from = Math.min(safePage * TOP_PAGE_SIZE, top.size());
        int to = Math.min(from + TOP_PAGE_SIZE, top.size());
        return new PageImpl<>(top.subList(from, to), PageRequest.of(safePage, TOP_PAGE_SIZE), top.size());
    }

    private Specification<Product> filter(SearchCriteria c) {
        return (root, query, cb) -> {
            List<Predicate> where = new ArrayList<>();
            Join<Object, Object> store = root.join("store");
            Join<Object, Object> category = root.join("category");
            where.add(cb.equal(root.get("status"), ProductStatus.APPROVED));
            where.add(cb.isTrue(root.get("active")));
            where.add(cb.equal(store.get("status"), StoreStatus.APPROVED));
            where.add(cb.isFalse(category.get("deleted")));

            if (c.getQ() != null && !c.getQ().isBlank()) {
                String like = "%" + c.getQ().trim().toLowerCase()
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_").replace("[", "\\[") + "%";
                where.add(cb.like(cb.lower(root.get("name")), like, '\\'));
            }
            if (c.getCategoryId() != null) { // gồm cả danh mục con
                Join<Object, Object> parent = category.join("parent", JoinType.LEFT);
                where.add(cb.or(cb.equal(category.get("id"), c.getCategoryId()),
                        cb.equal(parent.get("id"), c.getCategoryId())));
            }
            boolean byBrand = c.getBrand() != null && !c.getBrand().isBlank();
            boolean byMount = c.getMount() != null && !c.getMount().isBlank();
            if (byBrand || byMount) {
                Join<Object, Object> spec = root.join("spec");
                if (byBrand) where.add(cb.equal(spec.get("brand"), c.getBrand()));
                if (byMount) where.add(cb.equal(spec.get("lensMount"), c.getMount()));
            }
            if (c.getMinPrice() != null) where.add(cb.ge(root.<java.math.BigDecimal>get("effectivePrice"), c.getMinPrice()));
            if (c.getMaxPrice() != null) where.add(cb.le(root.<java.math.BigDecimal>get("effectivePrice"), c.getMaxPrice()));
            if (c.getRating() != null) where.add(cb.ge(root.<Double>get("ratingAvg"), c.getRating()));
            if (c.getStoreId() != null) where.add(cb.equal(store.get("id"), c.getStoreId()));
            return cb.and(where.toArray(new Predicate[0]));
        };
    }

    @Override
    public Product getVisible(Long id) {
        return products.findById(id)
                .filter(p -> p.getStatus() == ProductStatus.APPROVED && p.isActive()
                        && p.getStore().getStatus() == StoreStatus.APPROVED && !p.getCategory().isDeleted())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm"));
    }

    @Override
    public List<MenuCategory> menuCategories() {
        List<Object[]> rows = categories.findMenuRows();
        java.util.Map<Object, MenuCategory> roots = new java.util.LinkedHashMap<>();
        for (Object[] r : rows) {
            if (r[3] == null) roots.put(r[0], new MenuCategory((String) r[1], (String) r[2]));
        }
        for (Object[] r : rows) {
            MenuCategory parent = r[3] == null ? null : roots.get(r[3]);
            if (parent != null) parent.getChildren().add(new MenuCategory((String) r[1], (String) r[2]));
        }
        return new ArrayList<>(roots.values());
    }
    @Override public List<Category> allCategories() { return categories.findByDeletedFalseOrderBySortOrder(); }
    @Override public Category getCategory(String slug) {
        return categories.findBySlugAndDeletedFalse(slug)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
    }
    @Override public List<String> brands() { return products.findBrands(); }
    @Override public List<String> lensMounts() { return products.findLensMounts(); }
    @Override public List<Store> stores() { return stores.findByStatusOrderByRatingAvgDesc(StoreStatus.APPROVED); }
    @Override public Store getStore(Long id) {
        return stores.findByIdAndStatus(id, StoreStatus.APPROVED)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy cửa hàng"));
    }
}
