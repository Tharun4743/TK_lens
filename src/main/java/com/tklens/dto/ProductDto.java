package com.tklens.dto;

import com.tklens.domain.Finish;
import com.tklens.domain.Product;
import com.tklens.domain.ProductCategory;
import java.math.BigDecimal;

public record ProductDto(
        Long id,
        String name,
        ProductCategory category,
        Finish finish,
        String colorName,
        String hexColor,
        String textureUrl,
        BigDecimal pricePerUnit,
        String unit,
        double coveragePerUnitSqFt,
        String description) {

    public static ProductDto from(Product p) {
        return new ProductDto(p.getId(), p.getName(), p.getCategory(), p.getFinish(),
                p.getColorName(), p.getHexColor(), p.getTextureUrl(), p.getPricePerUnit(),
                p.getUnit(), p.getCoveragePerUnitSqFt(), p.getDescription());
    }
}