package com.tklens.dto;

import com.tklens.domain.SurfaceType;
import java.util.List;

/**
 * Detected room surfaces. Regions are expressed as percentages (0-100) of the
 * frame so the frontend can scale them to any canvas resolution.
 */
public record SurfaceDetectionResponse(
        String provider,
        List<SurfaceRegion> surfaces) {

    public record SurfaceRegion(
            SurfaceType type,
            double x,
            double y,
            double width,
            double height,
            double confidence) {
    }
}