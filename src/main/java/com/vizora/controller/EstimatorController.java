package com.vizora.controller;

import com.vizora.dto.EstimateRequest;
import com.vizora.dto.EstimateResponse;
import com.vizora.service.EstimatorService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/estimator")
public class EstimatorController {

    private final EstimatorService estimatorService;

    public EstimatorController(EstimatorService estimatorService) {
        this.estimatorService = estimatorService;
    }

    /**
     * Computes exact material quantities:
     * 2-coat multiplier for paint, +10% wastage buffer for tiles/wallpaper.
     */
    @PostMapping("/calculate")
    public EstimateResponse calculate(@Valid @RequestBody EstimateRequest request) {
        return estimatorService.calculate(request);
    }
}