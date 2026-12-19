package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.StatsResponse;
import com.example.poisystem.entity.QueryHot;
import com.example.poisystem.service.StatsService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api")
public class StatsController {
    private final StatsService statsService;
    private final com.example.poisystem.service.BankService bankService;
    private final com.example.poisystem.service.CommunityService communityService;
    private final JdbcTemplate jdbcTemplate;

    public StatsController(StatsService statsService,
                           com.example.poisystem.service.BankService bankService,
                           com.example.poisystem.service.CommunityService communityService,
                           JdbcTemplate jdbcTemplate) {
        this.statsService = statsService;
        this.bankService = bankService;
        this.communityService = communityService;
        this.jdbcTemplate = jdbcTemplate;
    }

    @GetMapping("/stats")
    public ApiResponse<StatsResponse> stats() {
        return ApiResponse.ok(statsService.overview());
    }

    @GetMapping("/hotspots")
    public ApiResponse<List<QueryHot>> hotspots(
            @RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(statsService.hotspots(limit));
    }

    @GetMapping("/stats/bank-density")
    public ApiResponse<List<Map<String, Object>>> bankDensity() {
        return ApiResponse.ok(statsService.bankDensity());
    }

    @GetMapping("/stats/completeness")
    public ApiResponse<Map<String, Object>> completeness() {
        return ApiResponse.ok(statsService.completeness());
    }

    @GetMapping("/communities/{id}/nearby-banks")
    public ApiResponse<List<Map<String, Object>>> nearbyBanks(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1000") int radius,
            @RequestParam(required = false) String serviceType,
            @RequestParam(defaultValue = "50") int limit) {
        com.example.poisystem.entity.Community community = communityService.get(id);
        return ApiResponse.ok(bankService.nearby(
                community.getLng(), community.getLat(), radius, limit, serviceType));
    }

    @GetMapping("/banks/{id}/nearby-communities")
    public ApiResponse<List<Map<String, Object>>> nearbyCommunities(
            @PathVariable Long id,
            @RequestParam(defaultValue = "1000") int radius,
            @RequestParam(defaultValue = "50") int limit) {
        com.example.poisystem.entity.Bank bank = bankService.get(id);
        return ApiResponse.ok(communityService.nearby(
                bank.getLng(), bank.getLat(), radius, limit));
    }

    @GetMapping("/health")
    public ResponseEntity<ApiResponse<Map<String, Object>>> health() {
        Map<String, Object> data = new java.util.LinkedHashMap<String, Object>();
        data.put("service", "poi-system");
        data.put("amapConfigured",
                System.getenv("AMAP_SERVER_KEY") != null
                        && !System.getenv("AMAP_SERVER_KEY").trim().isEmpty());
        try {
            jdbcTemplate.queryForObject("SELECT 1", Integer.class);
            data.put("database", "UP");
            data.put("status", "UP");
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception exception) {
            data.put("database", "DOWN");
            data.put("status", "DOWN");
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(ApiResponse.<Map<String, Object>>fail("数据库不可用"));
        }
    }
}

