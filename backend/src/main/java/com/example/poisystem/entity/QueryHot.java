package com.example.poisystem.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class QueryHot {
    private Long id;
    private BigDecimal lng;
    private BigDecimal lat;
    private Integer targetType;
    private Integer queryCount;
    private LocalDateTime lastQueryTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public BigDecimal getLng() {
        return lng;
    }

    public void setLng(BigDecimal lng) {
        this.lng = lng;
    }

    public BigDecimal getLat() {
        return lat;
    }

    public void setLat(BigDecimal lat) {
        this.lat = lat;
    }

    public Integer getTargetType() {
        return targetType;
    }

    public void setTargetType(Integer targetType) {
        this.targetType = targetType;
    }

    public Integer getQueryCount() {
        return queryCount;
    }

    public void setQueryCount(Integer queryCount) {
        this.queryCount = queryCount;
    }

    public LocalDateTime getLastQueryTime() {
        return lastQueryTime;
    }

    public void setLastQueryTime(LocalDateTime lastQueryTime) {
        this.lastQueryTime = lastQueryTime;
    }
}

