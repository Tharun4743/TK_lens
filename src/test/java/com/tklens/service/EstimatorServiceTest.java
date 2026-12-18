package com.tklens.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.tklens.domain.Finish;
import com.tklens.domain.Product;
import com.tklens.domain.ProductCategory;
import com.tklens.domain.SurfaceType;
import com.tklens.dto.EstimateRequest;
import com.tklens.dto.EstimateResponse;
import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class EstimatorServiceTest {

    private ProductService productService;
    private EstimatorService estimatorService;

    private final Product paint = new Product("Serene Teal Matt Emulsion", ProductCategory.PAINT,
            Finish.MATTE, "Serene Teal", "#2E6E65", null, new BigDecimal("340.00"), "litre", 110, null);
    private final Product tile = new Product("Carrara White Ceramic Tile", ProductCategory.TILE,
            Finish.POLISHED, "Carrara White", "#EDEDEA", null, new BigDecimal("1450.00"), "box", 10, null);
    private final Product wallpaper = new Product("Botanical Leaf Wallpaper", ProductCategory.WALLPAPER,
            Finish.TEXTURED, "Forest Leaf", "#4C6B4F", null, new BigDecimal("2200.00"), "roll", 56, null);

    @BeforeEach
    void setUp() {
        productService = mock(ProductService.class);
        when(productService.getEntity(1L)).thenReturn(paint);
        when(productService.getEntity(2L)).thenReturn(tile);
        when(productService.getEntity(3L)).thenReturn(wallpaper);
        estimatorService = new EstimatorService(productService);
    }

    // ---------------- Paint: 2-coat multiplier ----------------

    @Test
    void paintAppliesTwoCoatMultiplier() {
        // 12 ft x 10 ft wall = 120 sq.ft; 2 coats = 240 sq.ft; 110 sq.ft/litre -> ceil(2.18) = 3 litres
        EstimateResponse response = estimatorService.calculate(
                new EstimateRequest(1L, SurfaceType.WALL, 12.0, null, 10.0));

        assertThat(response.areaSqFt()).isEqualTo(120.0);
        assertThat(response.coatsApplied()).isEqualTo(2);
        assertThat(response.wastagePercent()).isEqualTo(0.0);
        assertThat(response.effectiveAreaSqFt()).isEqualTo(240.0);
        assertThat(response.requiredQuantity()).isEqualTo(3.0);
        assertThat(response.unit()).isEqualTo("litre");
        assertThat(response.estimatedCost()).isEqualByComparingTo(new BigDecimal("1020.00"));
    }

    @Test
    void paintRoundsUpToWholeUnits() {
        // 5 ft x 5 ft wall = 25 sq.ft; 2 coats = 50 sq.ft; 110 coverage -> ceil(0.45) = 1 litre
        EstimateResponse response = estimatorService.calculate(
                new EstimateRequest(1L, SurfaceType.WALL, 5.0, null, 5.0));

        assertThat(response.requiredQuantity()).isEqualTo(1.0);
    }

    // ---------------- Tiles / wallpaper: +10% wastage ----------------

    @Test
    void tileAppliesTenPercentWastageBuffer() {
        // 20 ft x 15 ft floor = 300 sq.ft; +10% = 330 sq.ft; 10 sq.ft/box -> ceil(33) = 33 boxes
        EstimateResponse response = estimatorService.calculate(
                new EstimateRequest(2L, SurfaceType.FLOOR, 20.0, 15.0, null));

        assertThat(response.areaSqFt()).isEqualTo(300.0);
        assertThat(response.coatsApplied()).isEqualTo(0);
        assertThat(response.wastagePercent()).isEqualTo(10.0);
        assertThat(response.effectiveAreaSqFt()).isEqualTo(330.0);
        assertThat(response.requiredQuantity()).isEqualTo(33.0);
        assertThat(response.estimatedCost()).isEqualByComparingTo(new BigDecimal("47850.00"));
    }

    @Test
    void wallpaperAppliesTenPercentWastageBuffer() {
        // 14 ft x 9 ft wall = 126 sq.ft; +10% = 138.6 sq.ft; 56 sq.ft/roll -> ceil(2.475) = 3 rolls
        EstimateResponse response = estimatorService.calculate(
                new EstimateRequest(3L, SurfaceType.WALL, 14.0, null, 9.0));

        assertThat(response.areaSqFt()).isEqualTo(126.0);
        assertThat(response.wastagePercent()).isEqualTo(10.0);
        assertThat(response.requiredQuantity()).isEqualTo(3.0);
    }

    // ---------------- Validation ----------------

    @Test
    void floorWithoutWidthIsRejected() {
        assertThatThrownBy(() -> estimatorService.calculate(
                new EstimateRequest(2L, SurfaceType.FLOOR, 20.0, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("widthFt");
    }

    @Test
    void wallWithoutHeightIsRejected() {
        assertThatThrownBy(() -> estimatorService.calculate(
                new EstimateRequest(1L, SurfaceType.WALL, 12.0, null, null)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("heightFt");
    }
}
