package com.camerachain.dto;

import com.camerachain.entity.CartItem;
import com.camerachain.entity.Store;
import java.math.BigDecimal;
import java.util.List;

public record CartStoreGroup(Store store, List<CartItem> items, BigDecimal subtotal) {
}
