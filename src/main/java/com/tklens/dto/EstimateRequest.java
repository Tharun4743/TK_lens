package com.tklens.dto;

import com.tklens.domain.SurfaceType;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Material estimation request.
 * <ul>
 *   <li>WALL / CEILING: provide {@code lengthFt} and {@code heightFt}.</li>
 *   <li>FLOOR: provide {@code lengthFt} and {@code widthFt}.</li>
 * </ul>
 */
public record EstimateRequest(
        @NotNull Long productId,
        @NotNull SurfaceType surfaceType,
        @NotNull @Positive double lengthFt,
        Double widthFt,
        Double heightFt) {
}