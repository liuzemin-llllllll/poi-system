package com.example.poisystem.dto;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.NotNull;
import java.math.BigDecimal;

public class CrawlRequest {
    @NotNull(message = "经度不能为空")
    @DecimalMin(value = "-180.0", message = "经度超出范围")
    @DecimalMax(value = "180.0", message = "经度超出范围")
    private BigDecimal lng;

    @NotNull(message = "纬度不能为空")
    @DecimalMin(value = "-90.0", message = "纬度超出范围")
    @DecimalMax(value = "90.0", message = "纬度超出范围")
    private BigDecimal lat;

    @Min(value = 100, message = "抓取半径不能小于100米")
    @Max(value = 5000, message = "抓取半径不能大于5000米")
    private Integer radius = 1000;

    @Min(value = 1, message = "任务类型必须为1、2或3")
    @Max(value = 3, message = "任务类型必须为1、2或3")
    private Integer taskType = 1;

    private String keyword;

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

    public Integer getRadius() {
        return radius;
    }

    public void setRadius(Integer radius) {
        this.radius = radius;
    }

    public Integer getTaskType() {
        return taskType;
    }

    public void setTaskType(Integer taskType) {
        this.taskType = taskType;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }
}

