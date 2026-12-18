package com.tklens.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * A camera frame captured client-side. {@code image} may be a raw base64
 * string or a full data URI ({@code data:image/jpeg;base64,...}).
 */
public record SurfaceDetectionRequest(
        @NotBlank String image,
        Integer frameWidth,
        Integer frameHeight) {
}