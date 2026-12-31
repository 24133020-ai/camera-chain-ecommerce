package com.camerachain.dto;

import java.math.BigDecimal;

public record CheckoutQuote(BigDecimal subtotal, BigDecimal shipping, BigDecimal discount, BigDecimal total) {
}
