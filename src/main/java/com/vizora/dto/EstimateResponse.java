package com.vizora.dto;

import java.math.BigDecimal;

public record EstimateResponse(
        Long productId,
        String productName,
        String surfaceType,
        double areaSqFt,
        int coatsApplied,
        double wastagePercent,
        double effectiveAreaSqFt,
        double coveragePerUnitSqFt,
        double requiredQuantity,
        String unit,
        BigDecimal estimatedCost) {
}