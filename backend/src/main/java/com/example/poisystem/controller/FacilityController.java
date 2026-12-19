package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.service.FacilityService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/communities")
public class FacilityController {
    private final FacilityService facilityService;

    public FacilityController(FacilityService facilityService) {
        this.facilityService = facilityService;
    }

    @GetMapping("/{id}/facilities")
    public ApiResponse<Map<String, Object>> facilities(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1000") int radius,
            @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(facilityService.forCommunity(id, radius, limit));
    }
}
