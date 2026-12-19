package com.example.poisystem.service;

import com.example.poisystem.dto.PageResult;
import com.example.poisystem.entity.Community;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.mapper.CommunityMapper;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Service
public class CommunityService {
    private final CommunityMapper communityMapper;

    public CommunityService(CommunityMapper communityMapper) {
        this.communityMapper = communityMapper;
    }

    public PageResult<Community> list(String keyword, Integer minPrice, Integer maxPrice,
                                      Integer buildYearFrom, Integer buildYearTo,
                                      BigDecimal minLng, BigDecimal maxLng,
                                      BigDecimal minLat, BigDecimal maxLat,
                                      String sort, int page, int size) {
        int safePage = Math.max(1, page);
        int safeSize = Math.min(100, Math.max(1, size));
        String orderBy = resolveOrder(sort);
        List<Community> records = communityMapper.findPage(
                emptyToNull(keyword), minPrice, maxPrice, buildYearFrom, buildYearTo,
                minLng, maxLng, minLat, maxLat, orderBy,
                safeSize, (safePage - 1) * safeSize);
        long total = communityMapper.countPage(
                emptyToNull(keyword), minPrice, maxPrice, buildYearFrom, buildYearTo,
                minLng, maxLng, minLat, maxLat);
        return new PageResult<Community>(records, total, safePage, safeSize);
    }

    public Community get(Long id) {
        Community community = communityMapper.selectById(id);
        if (community == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "小区不存在");
        }
        return community;
    }

    public List<Community> all(int limit) {
        return communityMapper.selectAll(Math.min(500, Math.max(1, limit)));
    }

    public List<Map<String, Object>> nearby(BigDecimal lng, BigDecimal lat, int radius, int limit) {
        int safeRadius = Math.min(5000, Math.max(100, radius));
        return communityMapper.findNearby(lng, lat, safeRadius, Math.min(100, Math.max(1, limit)));
    }

    private String resolveOrder(String sort) {
        if ("priceAsc".equals(sort)) {
            return "avg_price ASC";
        }
        if ("priceDesc".equals(sort)) {
            return "avg_price DESC";
        }
        if ("yearDesc".equals(sort)) {
            return "build_year DESC";
        }
        return "update_time DESC";
    }

    private String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}

