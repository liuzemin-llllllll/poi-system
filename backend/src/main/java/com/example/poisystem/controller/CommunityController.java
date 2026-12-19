package com.example.poisystem.controller;

import com.example.poisystem.dto.ApiResponse;
import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.Community;
import com.example.poisystem.service.CommunityService;
import com.example.poisystem.service.QueryHotService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

@RestController
@RequestMapping({"/api/communities", "/api/community"})
public class CommunityController {
    private final CommunityService communityService;
    private final QueryHotService queryHotService;

    public CommunityController(CommunityService communityService,
                               QueryHotService queryHotService) {
        this.communityService = communityService;
        this.queryHotService = queryHotService;
    }

    @GetMapping({"", "/page"})
    public ApiResponse<PageResult<Community>> page(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Integer minPrice,
            @RequestParam(required = false) Integer maxPrice,
            @RequestParam(required = false) Integer buildYearFrom,
            @RequestParam(required = false) Integer buildYearTo,
            @RequestParam(required = false) BigDecimal minLng,
            @RequestParam(required = false) BigDecimal maxLng,
            @RequestParam(required = false) BigDecimal minLat,
            @RequestParam(required = false) BigDecimal maxLat,
            @RequestParam(defaultValue = "updated") String sort,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) BigDecimal centerLng,
            @RequestParam(required = false) BigDecimal centerLat) {
        queryHotService.record(centerLng, centerLat, QueryHotService.TARGET_COMMUNITY);
        return ApiResponse.ok(communityService.list(keyword, minPrice, maxPrice,
                buildYearFrom, buildYearTo, minLng, maxLng, minLat, maxLat,
                sort, page, size));
    }

    @GetMapping("/list")
    public ApiResponse<List<Community>> list(
            @RequestParam(defaultValue = "500") int limit,
            @RequestParam(required = false) BigDecimal centerLng,
            @RequestParam(required = false) BigDecimal centerLat) {
        queryHotService.record(centerLng, centerLat, QueryHotService.TARGET_COMMUNITY);
        return ApiResponse.ok(communityService.all(limit));
    }

    @GetMapping("/{id}")
    public ApiResponse<Community> detail(@PathVariable Long id) {
        return ApiResponse.ok(communityService.get(id));
    }
}

