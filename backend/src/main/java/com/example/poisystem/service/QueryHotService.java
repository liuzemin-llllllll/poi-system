package com.example.poisystem.service;

import com.example.poisystem.entity.QueryHot;
import com.example.poisystem.mapper.QueryHotMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class QueryHotService {
    public static final int TARGET_BANK = 1;
    public static final int TARGET_COMMUNITY = 2;
    public static final int TARGET_ALL = 3;

    private final QueryHotMapper queryHotMapper;

    public QueryHotService(QueryHotMapper queryHotMapper) {
        this.queryHotMapper = queryHotMapper;
    }

    /**
     * 兼容旧调用：未声明查询类型的调用按“全部类型”记录。
     */
    @Transactional
    public void record(BigDecimal lng, BigDecimal lat) {
        record(lng, lat, TARGET_ALL);
    }

    /**
     * 按 3 位小数网格（约 100 米）聚合查询热点。
     * targetType 用于区分银行查询和小区查询，调度器据此生成不同任务。
     */
    @Transactional
    public void record(BigDecimal lng, BigDecimal lat, Integer targetType) {
        if (lng == null || lat == null) {
            return;
        }
        int safeTargetType = targetType == null ? TARGET_ALL : targetType;
        if (safeTargetType < TARGET_BANK || safeTargetType > TARGET_ALL) {
            safeTargetType = TARGET_ALL;
        }
        BigDecimal gridLng = lng.setScale(3, RoundingMode.HALF_UP);
        BigDecimal gridLat = lat.setScale(3, RoundingMode.HALF_UP);
        QueryHot existing = queryHotMapper.selectByGrid(gridLng, gridLat, safeTargetType);
        if (existing != null) {
            queryHotMapper.increment(existing.getId());
            return;
        }
        QueryHot hot = new QueryHot();
        hot.setLng(gridLng);
        hot.setLat(gridLat);
        hot.setTargetType(safeTargetType);
        hot.setQueryCount(1);
        try {
            queryHotMapper.insert(hot);
        } catch (DuplicateKeyException ignored) {
            QueryHot duplicate = queryHotMapper.selectByGrid(gridLng, gridLat, safeTargetType);
            if (duplicate != null) {
                queryHotMapper.increment(duplicate.getId());
            }
        }
    }

    public List<QueryHot> top(int limit) {
        return queryHotMapper.topHot(Math.min(50, Math.max(1, limit)));
    }
}
