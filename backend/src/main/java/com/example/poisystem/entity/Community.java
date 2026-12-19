package com.example.poisystem.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public class Community {
    private Long id;
    private String city;
    private String name;
    private String address;
    private BigDecimal lng;
    private BigDecimal lat;
    private Integer buildYear;
    private String buildYearSource;
    private Integer avgPrice;
    private BigDecimal rentUnitPrice;
    private BigDecimal rentLowDensity;
    private BigDecimal rentMultiStorey;
    private BigDecimal rentHighRise;
    private String district;
    private String districtSource;
    private String street;
    private String propertyCompany;
    private Integer listingCount;
    private String source;
    private String sourcePoiId;
    private LocalDateTime lastSeenAt;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCity() {
        return city;
    }

    public void setCity(String city) {
        this.city = city;
    }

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

    public String getBuildYearSource() {
        return buildYearSource;
    }

    public void setBuildYearSource(String buildYearSource) {
        this.buildYearSource = buildYearSource;
    }

    public Integer getAvgPrice() {
        return avgPrice;
    }

    public void setAvgPrice(Integer avgPrice) {
        this.avgPrice = avgPrice;
    }

    public BigDecimal getRentUnitPrice() {
        return rentUnitPrice;
    }

    public void setRentUnitPrice(BigDecimal rentUnitPrice) {
        this.rentUnitPrice = rentUnitPrice;
    }

    public BigDecimal getRentLowDensity() {
        return rentLowDensity;
    }

    public void setRentLowDensity(BigDecimal rentLowDensity) {
        this.rentLowDensity = rentLowDensity;
    }

    public BigDecimal getRentMultiStorey() {
        return rentMultiStorey;
    }

    public void setRentMultiStorey(BigDecimal rentMultiStorey) {
        this.rentMultiStorey = rentMultiStorey;
    }

    public BigDecimal getRentHighRise() {
        return rentHighRise;
    }

    public void setRentHighRise(BigDecimal rentHighRise) {
        this.rentHighRise = rentHighRise;
    }

    public String getDistrict() {
        return district;
    }

    public void setDistrict(String district) {
        this.district = district;
    }

    public String getDistrictSource() {
        return districtSource;
    }

    public void setDistrictSource(String districtSource) {
        this.districtSource = districtSource;
    }

    public String getStreet() {
        return street;
    }

    public void setStreet(String street) {
        this.street = street;
    }

    public String getPropertyCompany() {
        return propertyCompany;
    }

    public void setPropertyCompany(String propertyCompany) {
        this.propertyCompany = propertyCompany;
    }

    public Integer getListingCount() {
        return listingCount;
    }

    public void setListingCount(Integer listingCount) {
        this.listingCount = listingCount;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getSourcePoiId() {
        return sourcePoiId;
    }

    public void setSourcePoiId(String sourcePoiId) {
        this.sourcePoiId = sourcePoiId;
    }

    public LocalDateTime getLastSeenAt() {
        return lastSeenAt;
    }

    public void setLastSeenAt(LocalDateTime lastSeenAt) {
        this.lastSeenAt = lastSeenAt;
    }

    public LocalDateTime getCreateTime() {
        return createTime;
    }

    public void setCreateTime(LocalDateTime createTime) {
        this.createTime = createTime;
    }

    public LocalDateTime getUpdateTime() {
        return updateTime;
    }

    public void setUpdateTime(LocalDateTime updateTime) {
        this.updateTime = updateTime;
    }
}

