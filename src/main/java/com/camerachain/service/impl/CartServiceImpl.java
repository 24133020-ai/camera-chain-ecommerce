package com.camerachain.service.impl;

import com.camerachain.dto.CartStoreGroup;
import com.camerachain.entity.*;
import com.camerachain.repository.*;
import com.camerachain.service.BusinessException;
import com.camerachain.service.NotFoundException;
import com.camerachain.service.cart.CartService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.*;

@Service
public class CartServiceImpl implements CartService {

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductRepository productRepository;
    private final StyleValueRepository styleValueRepository;
    private final UserRepository userRepository;

    public CartServiceImpl(CartRepository cartRepository,
                           CartItemRepository cartItemRepository,
                           ProductRepository productRepository,
                           StyleValueRepository styleValueRepository,
                           UserRepository userRepository) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.productRepository = productRepository;
        this.styleValueRepository = styleValueRepository;
        this.userRepository = userRepository;
    }

    private Cart getOrCreateCart(Long userId) {
        return cartRepository.findByUserId(userId).orElseGet(() -> {
            User user = userRepository.findById(userId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy người dùng"));
            Cart cart = new Cart();
            cart.setUser(user);
            return cartRepository.save(cart);
        });
    }

    @Override
    @Transactional(readOnly = true)
    public List<CartStoreGroup> getGroupedCart(Long userId) {
        Optional<Cart> cartOpt = cartRepository.findByUserId(userId);
        if (cartOpt.isEmpty()) return List.of();
        List<CartItem> items = cartItemRepository.findByCartIdOrderByIdAsc(cartOpt.get().getId());
        Map<Long, List<CartItem>> byStore = new LinkedHashMap<>();
        Map<Long, Store> storeMap = new LinkedHashMap<>();
        for (CartItem item : items) {
            Store store = item.getProduct().getStore();
            storeMap.putIfAbsent(store.getId(), store);
            byStore.computeIfAbsent(store.getId(), k -> new ArrayList<>()).add(item);
        }
        List<CartStoreGroup> groups = new ArrayList<>();
        for (Map.Entry<Long, List<CartItem>> e : byStore.entrySet()) {
            BigDecimal subtotal = e.getValue().stream()
                    .filter(CartItem::isSelected)
                    .map(i -> i.getProduct().getCurrentPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                    .reduce(BigDecimal.ZERO, BigDecimal::add);
            groups.add(new CartStoreGroup(storeMap.get(e.getKey()), e.getValue(), subtotal));
        }
        return groups;
    }

    @Override
    @Transactional(readOnly = true)
    public List<CartItem> getSelectedItems(Long userId) {
        return cartRepository.findByUserId(userId)
                .map(c -> cartItemRepository.findByCartIdAndSelectedTrue(c.getId()))
                .orElse(List.of());
    }

    @Override
    @Transactional
    public void addItem(Long userId, Long productId, Long styleValueId, int quantity) {
        if (quantity < 1) {
            throw new BusinessException("Số lượng phải lớn hơn hoặc bằng 1");
        }
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm"));
        if (!product.isActive() || product.getStatus() != ProductStatus.APPROVED
                || !product.getStore().isOpen() || product.getStore().getStatus() != StoreStatus.APPROVED) {
            throw new BusinessException("Sản phẩm hiện không thể mua");
        }
        if (product.getStock() < quantity) {
            throw new BusinessException("Sản phẩm '" + product.getName() + "' chỉ còn " + product.getStock() + " trong kho");
        }

        StyleValue styleValue = null;
        if (styleValueId != null) {
            styleValue = styleValueRepository.findById(styleValueId)
                    .filter(value -> !value.isDeleted() && !value.getStyle().isDeleted()
                            && product.getStyleValues().contains(value))
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy phiên bản sản phẩm"));
        }

        Cart cart = getOrCreateCart(userId);
        Optional<CartItem> existing = styleValue != null
                ? cartItemRepository.findByCartIdAndProductIdAndStyleValueId(cart.getId(), productId, styleValueId)
                : cartItemRepository.findByCartIdAndProductIdAndStyleValueIsNull(cart.getId(), productId);

        if (existing.isPresent()) {
            CartItem item = existing.get();
            int newQty = item.getQuantity() + quantity;
            if (newQty > product.getStock()) {
                throw new BusinessException("Tổng số lượng vượt quá tồn kho (" + product.getStock() + ")");
            }
            item.setQuantity(newQty);
            item.setSelected(true);
            cartItemRepository.save(item);
        } else {
            CartItem item = new CartItem();
            item.setCart(cart);
            item.setProduct(product);
            item.setStyleValue(styleValue);
            item.setQuantity(quantity);
            item.setSelected(true);
            cartItemRepository.save(item);
        }
    }

    @Override
    @Transactional
    public void updateQuantity(Long userId, Long cartItemId, int quantity) {
        Cart cart = getOrCreateCart(userId);
        CartItem item = cartItemRepository.findById(cartItemId)
                .filter(i -> i.getCart().getId().equals(cart.getId()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm trong giỏ"));
        if (quantity < 1) {
            cartItemRepository.delete(item);
            return;
        }
        int stock = item.getProduct().getStock();
        if (quantity > stock) {
            throw new BusinessException("Số lượng vượt quá tồn kho hiện có (" + stock + ")");
        }
        item.setQuantity(quantity);
        cartItemRepository.save(item);
    }

    @Override
    @Transactional
    public void toggleSelected(Long userId, Long cartItemId, boolean selected) {
        Cart cart = getOrCreateCart(userId);
        CartItem item = cartItemRepository.findById(cartItemId)
                .filter(i -> i.getCart().getId().equals(cart.getId()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm trong giỏ"));
        item.setSelected(selected);
        cartItemRepository.save(item);
    }

    @Override
    @Transactional
    public void toggleStoreSelected(Long userId, Long storeId, boolean selected) {
        Cart cart = getOrCreateCart(userId);
        List<CartItem> items = cartItemRepository.findByCartIdOrderByIdAsc(cart.getId());
        for (CartItem item : items) {
            if (item.getProduct().getStore().getId().equals(storeId)) {
                item.setSelected(selected);
                cartItemRepository.save(item);
            }
        }
    }

    @Override
    @Transactional
    public void removeItem(Long userId, Long cartItemId) {
        Cart cart = getOrCreateCart(userId);
        CartItem item = cartItemRepository.findById(cartItemId)
                .filter(i -> i.getCart().getId().equals(cart.getId()))
                .orElseThrow(() -> new NotFoundException("Không tìm thấy sản phẩm trong giỏ"));
        cartItemRepository.delete(item);
    }

    @Override
    @Transactional(readOnly = true)
    public BigDecimal calculateSelectedSubtotal(Long userId) {
        return getSelectedItems(userId).stream()
                .map(i -> i.getProduct().getCurrentPrice().multiply(BigDecimal.valueOf(i.getQuantity())))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    @Override
    @Transactional(readOnly = true)
    public long countItems(Long userId) {
        return cartRepository.findByUserId(userId)
                .map(c -> cartItemRepository.countByCartId(c.getId()))
                .orElse(0L);
    }
}
