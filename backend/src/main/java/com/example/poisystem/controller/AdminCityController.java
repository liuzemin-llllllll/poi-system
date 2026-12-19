package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.service.CityDataService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/city")
public class AdminCityController {
    private final CityDataService cityDataService;

    public AdminCityController(CityDataService cityDataService) {
        this.cityDataService = cityDataService;
    }

    @GetMapping("/geocode-gaps")
    public ApiResponse<PageResult<Map<String, Object>>> geocodeGaps(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(cityDataService.geocodeGaps(type, city, page, size));
    }

    @PostMapping("/geocode")
    public ApiResponse<Map<String, Object>> geocode(@RequestBody Map<String, Object> body) {
        String type = body.get("type") == null ? null : String.valueOf(body.get("type"));
        Object rawId = body.get("id");
        if (rawId == null) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "缺少记录 ID");
        }
        long id;
        try {
            id = Long.parseLong(String.valueOf(rawId));
        } catch (NumberFormatException exception) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "记录 ID 格式无效");
        }
        return ApiResponse.ok(cityDataService.geocodeFacility(type, id));
    }
}
