package com.example.poisystem.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class FacilityService {
    private static final double EARTH_RADIUS_METERS = 6371000.0;

    private final JdbcTemplate jdbcTemplate;

    private static final List<FacilityType> TYPES = Arrays.asList(
            new FacilityType("bus_stop", "公交站", "bus_stop", "location"),
            new FacilityType("parking_lot", "停车场", "parking_lot", "address"),
            new FacilityType("community_health_station", "社康", "community_health_station", "address"),
            new FacilityType("kindergarten", "幼儿园", "kindergarten", "address"),
            new FacilityType("school", "学校", "school", "address"),
            new FacilityType("district_medical_institution", "医院/诊所", "district_medical_institution", "address"),
            new FacilityType("housing_project", "保障房", "housing_project", "address"),
            new FacilityType("bank_reference", "银行", "bank_reference", "address")
    );

    public FacilityService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<String, Long> countsForCommunity(Long communityId, int radius) {
        Map<String, Long> result = new LinkedHashMap<String, Long>();
        Map<String, Object> community = jdbcTemplate.queryForMap(
                "SELECT lng,lat FROM community WHERE id=?", communityId);
        BigDecimal lng = toBigDecimal(community.get("lng"));
        BigDecimal lat = toBigDecimal(community.get("lat"));
        int safeRadius = Math.min(5000, Math.max(100, radius));
        for (FacilityType type : TYPES) {
            long count = 0;
            if (lng != null && lat != null) {
                count = countNearby(type, lng, lat, safeRadius);
            }
            result.put(type.type, count);
        }
        return result;
    }

    public Map<String, Object> forCommunity(Long communityId, int radius, int limit) {
        Map<String, Object> community = jdbcTemplate.queryForMap(
                "SELECT id,name,city,district,district_source,lng,lat FROM community WHERE id=?", communityId);
        BigDecimal lng = toBigDecimal(community.get("lng"));
        BigDecimal lat = toBigDecimal(community.get("lat"));
        String district = community.get("district") == null ? null : String.valueOf(community.get("district"));
        String normalizedDistrict = normalizeDistrict(district);
        int safeRadius = Math.min(5000, Math.max(100, radius));
        int safeLimit = Math.min(20, Math.max(1, limit));

        List<Map<String, Object>> groups = new ArrayList<Map<String, Object>>();
        for (FacilityType type : TYPES) {
            List<Map<String, Object>> items = new ArrayList<Map<String, Object>>();
            long count = 0;
            boolean fallback = false;
            if (lng != null && lat != null) {
                items = queryNearby(type, lng, lat, safeRadius, safeLimit);
                count = countNearby(type, lng, lat, safeRadius);
            }
            if (count == 0 && normalizedDistrict != null) {
                items = queryDistrict(type, normalizedDistrict, safeLimit);
                count = countDistrict(type, normalizedDistrict);
                fallback = count > 0;
            }
            Map<String, Object> group = new LinkedHashMap<String, Object>();
            group.put("type", type.type);
            group.put("label", type.label);
            group.put("count", count);
            group.put("fallback", fallback);
            group.put("items", items);
            groups.add(group);
        }

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("community", community);
        result.put("radius", safeRadius);
        result.put("groups", groups);
        return result;
    }

    private List<Map<String, Object>> queryNearby(FacilityType type, BigDecimal lng, BigDecimal lat,
                                                  int radius, int limit) {
        String distance = distanceSql();
        int fetchLimit = Math.min(60, Math.max(limit * 3, limit));
        String sql = "SELECT id,name," + type.addressColumn + " AS address,lng,lat," +
                "ROUND(" + distance + ") AS distance_meters FROM " + type.table +
                " WHERE lng IS NOT NULL AND lat IS NOT NULL AND " + distance + " <= ?" +
                " ORDER BY distance_meters ASC LIMIT ?";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                sql, lat, lat, lng, lat, lat, lng, radius, fetchLimit);
        return dedupe(type, rows, limit);
    }

    private long countNearby(FacilityType type, BigDecimal lng, BigDecimal lat, int radius) {
        String distance = distanceSql();
        String sql = "SELECT " + countExpression(type) + " FROM " + type.table +
                " WHERE lng IS NOT NULL AND lat IS NOT NULL AND " + distance + " <= ?";
        Long value = jdbcTemplate.queryForObject(sql, Long.class, lat, lat, lng, radius);
        return value == null ? 0 : value;
    }

    private List<Map<String, Object>> queryDistrict(FacilityType type, String district, int limit) {
        int fetchLimit = Math.min(60, Math.max(limit * 3, limit));
        String sql = "SELECT id,name," + type.addressColumn + " AS address,lng,lat,NULL AS distance_meters FROM " +
                type.table + " WHERE REPLACE(REPLACE(IFNULL(district,''),'区',''),'新区','') = ? LIMIT ?";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(sql, district, fetchLimit);
        return dedupe(type, rows, limit);
    }

    private long countDistrict(FacilityType type, String district) {
        String sql = "SELECT " + countExpression(type) + " FROM " + type.table +
                " WHERE REPLACE(REPLACE(IFNULL(district,''),'区',''),'新区','') = ?";
        Long value = jdbcTemplate.queryForObject(sql, Long.class, district);
        return value == null ? 0 : value;
    }

    private String countExpression(FacilityType type) {
        return "bus_stop".equals(type.type) ? "COUNT(DISTINCT name)" : "COUNT(*)";
    }

    private List<Map<String, Object>> dedupe(FacilityType type, List<Map<String, Object>> rows, int limit) {
        if (!"bus_stop".equals(type.type)) {
            return rows.size() > limit ? new ArrayList<Map<String, Object>>(rows.subList(0, limit)) : rows;
        }
        Map<String, Map<String, Object>> unique = new LinkedHashMap<String, Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            Object name = row.get("name");
            String key = name == null ? String.valueOf(row.get("id")) : String.valueOf(name);
            if (!unique.containsKey(key)) {
                unique.put(key, row);
            }
            if (unique.size() >= limit) {
                break;
            }
        }
        return new ArrayList<Map<String, Object>>(unique.values());
    }

    private String distanceSql() {
        return "(6371000 * 2 * ASIN(SQRT(POWER(SIN(RADIANS(lat - ?) / 2), 2) + " +
                "COS(RADIANS(?)) * COS(RADIANS(lat)) * POWER(SIN(RADIANS(lng - ?) / 2), 2))))";
    }

    private String normalizeDistrict(String district) {
        if (district == null) {
            return null;
        }
        String value = district.replace("区", "").replace("新区", "").trim();
        return value.isEmpty() ? null : value;
    }

    private BigDecimal toBigDecimal(Object value) {
        if (value == null) {
            return null;
        }
        if (value instanceof BigDecimal) {
            return (BigDecimal) value;
        }
        if (value instanceof Number) {
            return BigDecimal.valueOf(((Number) value).doubleValue());
        }
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (NumberFormatException exception) {
            return null;
        }
    }

    private static final class FacilityType {
        private final String type;
        private final String label;
        private final String table;
        private final String addressColumn;

        private FacilityType(String type, String label, String table, String addressColumn) {
            this.type = type;
            this.label = label;
            this.table = table;
            this.addressColumn = addressColumn;
        }
    }
}
