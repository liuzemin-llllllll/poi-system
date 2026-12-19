package com.example.poisystem.dto;

import javax.validation.constraints.DecimalMax;
import javax.validation.constraints.DecimalMin;
import javax.validation.constraints.Max;
import javax.validation.constraints.Min;
import javax.validation.constraints.Size;
import java.math.BigDecimal;

public class CommunityAdminRequest {
    @Size(max = 255)
    private String name;

    @Size(max = 500)
    private String address;

    @DecimalMin("-180.0")
    @DecimalMax("180.0")
    private BigDecimal lng;

    @DecimalMin("-90.0")
    @DecimalMax("90.0")
    private BigDecimal lat;

    @Min(1900)
    @Max(2100)
    private Integer buildYear;

    @Min(0)
    private Integer avgPrice;

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getAddress() {
        return address;
    }

    public void setAddress(String address) {
        this.address = address;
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

    public Integer getBuildYear() {
        return buildYear;
    }

    public void setBuildYear(Integer buildYear) {
        this.buildYear = buildYear;
    }

    public Integer getAvgPrice() {
        return avgPrice;
    }

    public void setAvgPrice(Integer avgPrice) {
        this.avgPrice = avgPrice;
    }
}

