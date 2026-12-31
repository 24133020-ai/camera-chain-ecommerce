package com.camerachain.service.cart;

import com.camerachain.dto.CartStoreGroup;
import com.camerachain.entity.CartItem;
import java.math.BigDecimal;
import java.util.List;

public interface CartService {
    List<CartStoreGroup> getGroupedCart(Long userId);
    List<CartItem> getSelectedItems(Long userId);
    void addItem(Long userId, Long productId, Long styleValueId, int quantity);
    void updateQuantity(Long userId, Long cartItemId, int quantity);
    void toggleSelected(Long userId, Long cartItemId, boolean selected);
    void toggleStoreSelected(Long userId, Long storeId, boolean selected);
    void removeItem(Long userId, Long cartItemId);
    BigDecimal calculateSelectedSubtotal(Long userId);
    long countItems(Long userId);
}
