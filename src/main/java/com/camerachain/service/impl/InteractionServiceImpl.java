package com.camerachain.service.impl;

import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.user.InteractionService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class InteractionServiceImpl implements InteractionService {
    private final UserRepository users;
    private final ProductRepository products;
    private final StoreRepository stores;
    private final UserFollowProductRepository favoriteRepo;
    private final UserFollowStoreRepository followRepo;
    private final ViewedProductRepository viewedRepo;

    public InteractionServiceImpl(UserRepository users, ProductRepository products, StoreRepository stores,
                                  UserFollowProductRepository favoriteRepo, UserFollowStoreRepository followRepo,
                                  ViewedProductRepository viewedRepo) {
        this.users = users;
        this.products = products;
        this.stores = stores;
        this.favoriteRepo = favoriteRepo;
        this.followRepo = followRepo;
        this.viewedRepo = viewedRepo;
    }

    @Override
    public boolean toggleFavorite(Long userId, Long productId) {
        Product product = products.findById(productId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm"));
        var existing = favoriteRepo.findByUserIdAndProductId(userId, productId);
        if (existing.isPresent()) {
            favoriteRepo.delete(existing.get());
        } else {
            UserFollowProduct f = new UserFollowProduct();
            f.setUser(users.getReferenceById(userId));
            f.setProduct(product);
            favoriteRepo.save(f);
        }
        favoriteRepo.flush();
        product.setFavoriteCount((int) favoriteRepo.countByProductId(productId));
        return existing.isEmpty();
    }

    @Override
    public boolean toggleFollow(Long userId, Long storeId) {
        Store store = stores.findById(storeId).orElseThrow(() -> new NotFoundException("Không tìm thấy cửa hàng"));
        var existing = followRepo.findByUserIdAndStoreId(userId, storeId);
        if (existing.isPresent()) {
            followRepo.delete(existing.get());
            return false;
        }
        UserFollowStore f = new UserFollowStore();
        f.setUser(users.getReferenceById(userId));
        f.setStore(store);
        followRepo.save(f);
        return true;
    }

    @Override public boolean isFavorite(Long userId, Long productId) { return favoriteRepo.existsByUserIdAndProductId(userId, productId); }
    @Override public boolean isFollowing(Long userId, Long storeId) { return followRepo.existsByUserIdAndStoreId(userId, storeId); }
    @Override public long followerCount(Long storeId) { return followRepo.countByStoreId(storeId); }

    @Override
    public void recordView(Long userId, Long productId) {
        ViewedProduct view = viewedRepo.findByUserIdAndProductId(userId, productId).orElseGet(() -> {
            ViewedProduct v = new ViewedProduct();
            v.setUser(users.getReferenceById(userId));
            v.setProduct(products.getReferenceById(productId));
            return v;
        });
        view.setViewedAt(LocalDateTime.now());
        viewedRepo.save(view);
    }

    @Override
    public Page<Product> favorites(Long userId, int page) {
        return favoriteRepo.findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(Math.max(page, 0), 12))
                .map(UserFollowProduct::getProduct);
    }

    @Override
    public List<Store> followedStores(Long userId) {
        return followRepo.findByUserIdOrderByCreatedAtDesc(userId).stream().map(UserFollowStore::getStore).toList();
    }

    @Override
    public Page<Product> viewed(Long userId, int page) {
        return viewedRepo.findByUserIdOrderByViewedAtDesc(userId, PageRequest.of(Math.max(page, 0), 12))
                .map(ViewedProduct::getProduct);
    }
}
