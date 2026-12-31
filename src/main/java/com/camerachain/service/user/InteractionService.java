package com.camerachain.service.user;

import com.camerachain.entity.*;
import org.springframework.data.domain.Page;
import java.util.List;

public interface InteractionService {
    boolean toggleFavorite(Long userId, Long productId);
    boolean toggleFollow(Long userId, Long storeId);
    boolean isFavorite(Long userId, Long productId);
    boolean isFollowing(Long userId, Long storeId);
    long followerCount(Long storeId);
    void recordView(Long userId, Long productId);
    Page<Product> favorites(Long userId, int page);
    List<Store> followedStores(Long userId);
    Page<Product> viewed(Long userId, int page);
}
