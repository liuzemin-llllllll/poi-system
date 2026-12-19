package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.Bank;
import com.example.poisystem.service.BankService;
import com.example.poisystem.service.QueryHotService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping({"/api/banks", "/api/bank"})
public class BankController {
    private final BankService bankService;
    private final QueryHotService queryHotService;

    public BankController(BankService bankService, QueryHotService queryHotService) {
        this.bankService = bankService;
        this.queryHotService = queryHotService;
    }

    @GetMapping({"", "/page"})
    public ApiResponse<PageResult<Bank>> page(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String serviceType,
            @RequestParam(required = false) BigDecimal minLng,
            @RequestParam(required = false) BigDecimal maxLng,
            @RequestParam(required = false) BigDecimal minLat,
            @RequestParam(required = false) BigDecimal maxLat,
            @RequestParam(defaultValue = "updated") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) BigDecimal centerLng,
            @RequestParam(required = false) BigDecimal centerLat) {
        queryHotService.record(centerLng, centerLat, QueryHotService.TARGET_BANK);
        return ApiResponse.ok(bankService.list(keyword, serviceType,
                minLng, maxLng, minLat, maxLat, sort, page, size));
    }

    @GetMapping("/list")
    public ApiResponse<List<Bank>> list(
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) BigDecimal centerLng,
            @RequestParam(required = false) BigDecimal centerLat) {
        queryHotService.record(centerLng, centerLat, QueryHotService.TARGET_BANK);
        return ApiResponse.ok(bankService.all(limit));
    }

    @GetMapping("/{id}")
    public ApiResponse<Bank> detail(@PathVariable Long id) {
        return ApiResponse.ok(bankService.get(id));
    }

    @GetMapping("/nearby")
    public ApiResponse<List<Map<String, Object>>> nearby(
            @RequestParam BigDecimal lng,
            @RequestParam BigDecimal lat,
            @RequestParam(defaultValue = "1000") int radius,
            @RequestParam(required = false) String serviceType,
            @RequestParam(defaultValue = "50") int limit) {
        return ApiResponse.ok(bankService.nearby(lng, lat, radius, limit, serviceType));
    }
}

