package com.tklens.dto;

import com.tklens.domain.OrderStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record OrderResponse(
        Long id,
        String orderNumber,
        String customerName,
        String email,
        String phone,
        String address,
        OrderStatus status,
        BigDecimal totalAmount,
        Instant createdAt,
        List<Item> items) {

    public record Item(
            Long productId,
            String productName,
            String unit,
            BigDecimal unitPrice,
            int quantity,
            BigDecimal lineTotal) {
    }
}