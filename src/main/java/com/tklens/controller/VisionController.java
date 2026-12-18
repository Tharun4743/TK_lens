package com.tklens.controller;

import com.tklens.dto.SurfaceDetectionRequest;
import com.tklens.dto.SurfaceDetectionResponse;
import com.tklens.service.VisionAiService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/vision")
public class VisionController {

    private final VisionAiService visionAiService;

    public VisionController(VisionAiService visionAiService) {
        this.visionAiService = visionAiService;
    }

    /**
     * Detects wall / floor / ceiling regions in a captured camera frame.
     * Provider chain: NVIDIA NIM -> Gemini Vision -> deterministic fallback.
     */
    @PostMapping("/detect-surfaces")
    public SurfaceDetectionResponse detectSurfaces(@Valid @RequestBody SurfaceDetectionRequest request) {
        return visionAiService.detect(request.image());
    }
}