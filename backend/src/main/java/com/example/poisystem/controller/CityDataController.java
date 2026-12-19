package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.service.CityDataService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/city")
public class CityDataController {
    private final CityDataService cityDataService;

    public CityDataController(CityDataService cityDataService) {
        this.cityDataService = cityDataService;
    }

    @GetMapping("/summary")
    public ApiResponse<Map<String, Object>> summary(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String scope) {
        return ApiResponse.ok(cityDataService.summary(city, scope));
    }

    @GetMapping("/facilities")
    public ApiResponse<PageResult<Map<String, Object>>> facilities(
            @RequestParam(defaultValue = "bus_stop") String type,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(cityDataService.facilities(type, city, district, keyword, page, size));
    }

    @GetMapping("/facilities/map")
    public ApiResponse<List<Map<String, Object>>> mapFacilities(
            @RequestParam(defaultValue = "bus_stop") String type,
            @RequestParam(required = false) String city,
            @RequestParam double minLng,
            @RequestParam double maxLng,
            @RequestParam double minLat,
            @RequestParam double maxLat,
            @RequestParam(defaultValue = "500") int limit) {
        return ApiResponse.ok(cityDataService.mapFacilities(
                type, city, minLng, maxLng, minLat, maxLat, limit));
    }

    @GetMapping("/data-quality")
    public ApiResponse<Map<String, Object>> dataQuality() {
        return ApiResponse.ok(cityDataService.dataQuality());
    }

    @GetMapping("/rents")
    public ApiResponse<PageResult<Map<String, Object>>> rents(
            @RequestParam(defaultValue = "village") String kind,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer maxRent,
            @RequestParam(required = false) String roomType,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(cityDataService.rents(
                kind, city, district, keyword, maxRent, roomType, page, size));
    }

    @GetMapping("/presales")
    public ApiResponse<PageResult<Map<String, Object>>> presales(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(cityDataService.presales(city, district, keyword, page, size));
    }

    @GetMapping("/reference-prices")
    public ApiResponse<PageResult<Map<String, Object>>> referencePrices(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(cityDataService.referencePrices(city, district, keyword, page, size));
    }

    @GetMapping("/property-evaluations")
    public ApiResponse<PageResult<Map<String, Object>>> propertyEvaluations(
            @RequestParam(required = false) String city,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String level,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(cityDataService.propertyEvaluations(city, keyword, level, page, size));
    }

    @GetMapping("/transactions")
    public ApiResponse<PageResult<Map<String, Object>>> transactions(
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "primary") String metric,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String areaType,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size) {
        return ApiResponse.ok(cityDataService.transactions(
                city, metric, district, category, areaType, fromDate, toDate, page, size));
    }

    @GetMapping("/transactions/summary")
    public ApiResponse<Map<String, Object>> transactionSummary(
            @RequestParam(required = false) String city,
            @RequestParam(defaultValue = "primary") String metric,
            @RequestParam(required = false) String district,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String areaType,
            @RequestParam(required = false) String fromDate,
            @RequestParam(required = false) String toDate) {
        return ApiResponse.ok(cityDataService.transactionSummary(
                city, metric, district, category, areaType, fromDate, toDate));
    }
}
