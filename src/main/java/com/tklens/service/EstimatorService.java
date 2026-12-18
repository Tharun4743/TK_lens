package com.tklens.service;

import com.tklens.domain.Product;
import com.tklens.domain.ProductCategory;
import com.tklens.domain.SurfaceType;
import com.tklens.dto.EstimateRequest;
import com.tklens.dto.EstimateResponse;
import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Service;

/**
 * Material quantity math for the TK Lens estimator.
 *
 * <ul>
 *   <li><b>Paint:</b> 2-coat multiplier &mdash; required litres =
 *       ceil(area &times; coats / coveragePerUnit).</li>
 *   <li><b>Tiles &amp; wallpaper:</b> +10% wastage buffer &mdash; required units =
 *       ceil(area &times; 1.10 / coveragePerUnit).</li>
 * </ul>
 */
@Service
public class EstimatorService {

    public static final int PAINT_COATS = 2;
    public static final double WASTAGE_BUFFER = 0.10;

    private final ProductService productService;

    public EstimatorService(ProductService productService) {
        this.productService = productService;
    }

    public EstimateResponse calculate(EstimateRequest request) {
        Product product = productService.getEntity(request.productId());
        double area = computeArea(request);

        int coats = 0;
        double wastage = 0.0;
        double effectiveArea = area;
        double requiredQuantity;

        if (product.getCategory() == ProductCategory.PAINT) {
            coats = PAINT_COATS;
            effectiveArea = area * PAINT_COATS;
            requiredQuantity = ceilToWhole(effectiveArea / product.getCoveragePerUnitSqFt());
        } else {
            wastage = WASTAGE_BUFFER * 100;
            effectiveArea = area * (1 + WASTAGE_BUFFER);
            requiredQuantity = ceilToWhole(effectiveArea / product.getCoveragePerUnitSqFt());
        }

        BigDecimal cost = product.getPricePerUnit()
                .multiply(BigDecimal.valueOf(requiredQuantity))
                .setScale(2, RoundingMode.HALF_UP);

        return new EstimateResponse(
                product.getId(),
                product.getName(),
                request.surfaceType().name(),
                round2(area),
                coats,
                round2(wastage),
                round2(effectiveArea),
                product.getCoveragePerUnitSqFt(),
                requiredQuantity,
                product.getUnit(),
                cost);
    }

    /**
     * Wall / ceiling area = length &times; height; floor area = length &times; width.
     */
    double computeArea(EstimateRequest request) {
        SurfaceType surface = request.surfaceType();
        if (surface == SurfaceType.FLOOR) {
            require(request.widthFt(), "widthFt is required for floor estimates");
            return request.lengthFt() * request.widthFt();
        }
        require(request.heightFt(), "heightFt is required for wall/ceiling estimates");
        return request.lengthFt() * request.heightFt();
    }

    private void require(Double value, String message) {
        if (value == null || value <= 0) {
            throw new IllegalArgumentException(message);
        }
    }

    private double ceilToWhole(double value) {
        return Math.ceil(value);
    }

    private double round2(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }
}