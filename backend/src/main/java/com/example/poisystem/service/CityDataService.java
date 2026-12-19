package com.example.poisystem.service;

import com.example.poisystem.dto.PageResult;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.util.AmapPoiClient;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 城市配套与住房租赁数据的统一查询服务。
 * 数据按 city 字段隔离，当前接入深圳，可在不改查询逻辑的前提下扩展其他城市。
 * 所有表名、列名均来自固定配置，用户参数只以占位符拼装，避免 SQL 注入。
 */
@Service
public class CityDataService {
    private static final long SUMMARY_TTL_MS = 5 * 60 * 1000L;

    private final JdbcTemplate jdbcTemplate;
    private final AmapPoiClient amapPoiClient;
    private final Map<String, SummaryCacheEntry> summaryCache =
            new ConcurrentHashMap<String, SummaryCacheEntry>();

    private static final List<FacilityConfig> FACILITIES = Arrays.asList(
            new FacilityConfig("bus_stop", "公交站", "bus_stop", "location",
                    ""),
            new FacilityConfig("parking_lot", "停车场", "parking_lot", "address",
                    ", price, price_unit, price_desc, spaces, status, phone"),
            new FacilityConfig("community_health_station", "社康中心", "community_health_station", "address",
                    ", phone, service_time, service_scope, status"),
            new FacilityConfig("kindergarten", "幼儿园", "kindergarten", "address",
                    ", level, nature, classes, students, phone"),
            new FacilityConfig("school", "学校", "school", "address",
                    ", school_type, nature, phone"),
            new FacilityConfig("district_medical_institution", "医院/诊所", "district_medical_institution", "address",
                    ", institution_type, level, phone, owner"),
            new FacilityConfig("housing_project", "保障性住房", "housing_project", "address",
                    ", target_group"),
            new FacilityConfig("bank_reference", "银行网点", "bank_reference", "address",
                    ", business_scope, industry_code")
    );

    private static final String[] CITY_TABLES = new String[]{
            "bus_stop", "parking_lot", "community_health_station", "kindergarten", "school",
            "district_medical_institution", "housing_project", "bank_reference",
            "village_rent_reference", "industrial_park_rent_reference", "presale_project",
            "housing_transaction_daily", "reference_price_api", "property_service_evaluation"
    };

    private static final List<String> PREFERRED_DISTRICT_ORDER = Arrays.asList(
            "福田", "罗湖", "南山", "盐田", "宝安", "龙岗", "龙华", "坪山", "光明", "大鹏", "深汕", "前海");

    public CityDataService(JdbcTemplate jdbcTemplate, AmapPoiClient amapPoiClient) {
        this.jdbcTemplate = jdbcTemplate;
        this.amapPoiClient = amapPoiClient;
    }

    public Map<String, Object> summary(String city, String scope) {
        String key = (city == null ? "" : city) + "|" + (scope == null ? "" : scope);
        SummaryCacheEntry entry = summaryCache.get(key);
        long now = System.currentTimeMillis();
        if (entry != null && now - entry.createdAt < SUMMARY_TTL_MS) {
            return entry.value;
        }
        Map<String, Object> value = buildSummary(city, scope);
        summaryCache.put(key, new SummaryCacheEntry(value, now));
        return value;
    }

    public void clearSummaryCache() {
        summaryCache.clear();
    }

    private Map<String, Object> buildSummary(String city, String scope) {
        String where = hasText(city) ? " WHERE city = ?" : "";
        Object[] args = hasText(city) ? new Object[]{city.trim()} : new Object[]{};
        List<Map<String, Object>> facilities = new ArrayList<Map<String, Object>>();
        for (FacilityConfig config : FACILITIES) {
            Map<String, Object> row = jdbcTemplate.queryForMap(
                    "SELECT COUNT(*) AS total, " +
                            "SUM(CASE WHEN lng IS NOT NULL AND lat IS NOT NULL THEN 1 ELSE 0 END) AS with_geo " +
                            "FROM " + config.table + where, args);
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("type", config.type);
            item.put("label", config.label);
            item.put("total", toLong(row.get("total")));
            item.put("withGeo", toLong(row.get("with_geo")));
            facilities.add(item);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("facilities", facilities);
        result.put("villageRent", count("village_rent_reference", where, args));
        result.put("industrialRent", count("industrial_park_rent_reference", where, args));
        result.put("presale", count("presale_project", where, args));
        result.put("referencePrice", count("reference_price_api", where, args));
        result.put("transaction", count("housing_transaction_daily", where, args));
        result.put("propertyEvaluation", count("property_service_evaluation", where, args));
        result.put("cities", cities(scope));
        result.put("districts", districts(city));
        result.put("updatedAt", latestUpdate(city));
        return result;
    }

    public PageResult<Map<String, Object>> facilities(String type, String city, String district, String keyword,
                                                       int page, int size) {
        FacilityConfig config = facilityConfig(type);
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        appendCity(where, args, city);
        appendDistrict(where, args, district);
        appendKeyword(where, args, keyword, "name", config.addressColumn);
        long total = countWithArgs("SELECT COUNT(*) FROM " + config.table + where, args);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, city, name, district, " + config.addressColumn + " AS address, lng, lat" +
                        config.extraColumns + " FROM " + config.table + where +
                        " ORDER BY id ASC LIMIT ? OFFSET ?",
                append(args, pageSize(size), offset(page, size)));
        return new PageResult<Map<String, Object>>(rows, total, page, pageSize(size));
    }

    public PageResult<Map<String, Object>> rents(String kind, String city, String district, String keyword,
                                                 Integer maxRent, String roomType, int page, int size) {
        boolean industrial = "industrial".equalsIgnoreCase(kind);
        String table = industrial ? "industrial_park_rent_reference" : "village_rent_reference";
        String columns = industrial
                ? "id, city, name, district, street, community_name, address, wl_price, cf_price, yf_price, lng, lat"
                : "id, city, name, district, street, address, low_price, one_price, two_price, three_price, lng, lat";
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        appendCity(where, args, city);
        appendDistrict(where, args, district);
        appendKeyword(where, args, keyword, "name", "address");
        if (!industrial && maxRent != null && maxRent > 0) {
            if (hasText(roomType)) {
                String column = villageRoomColumn(roomType);
                where.append(" AND ").append(column).append(" IS NOT NULL AND ")
                        .append(column).append(" <= ?");
                args.add(maxRent);
            } else {
                where.append(" AND (low_price <= ? OR one_price <= ? OR two_price <= ? OR three_price <= ?)");
                args.add(maxRent);
                args.add(maxRent);
                args.add(maxRent);
                args.add(maxRent);
            }
        }
        if (!industrial && hasText(roomType)) {
            where.append(" AND ").append(villageRoomColumn(roomType)).append(" IS NOT NULL");
        }
        long total = countWithArgs("SELECT COUNT(*) FROM " + table + where, args);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT " + columns + " FROM " + table + where +
                        " ORDER BY name ASC LIMIT ? OFFSET ?",
                append(args, pageSize(size), offset(page, size)));
        return new PageResult<Map<String, Object>>(rows, total, page, pageSize(size));
    }

    private String villageRoomColumn(String roomType) {
        if ("one".equalsIgnoreCase(roomType)) return "one_price";
        if ("two".equalsIgnoreCase(roomType)) return "two_price";
        if ("three".equalsIgnoreCase(roomType)) return "three_price";
        return "low_price";
    }

    public PageResult<Map<String, Object>> presales(String city, String district, String keyword,
                                                    int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        appendCity(where, args, city);
        appendDistrict(where, args, district);
        appendKeyword(where, args, keyword, "project_name", "site_address", "developer");
        long total = countWithArgs("SELECT COUNT(*) FROM presale_project" + where, args);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, city, project_name, district, site_address, issue_organ, issue_date, pass_date, " +
                        "purpose, building_names, house_suites, presell_area, developer, pre_sale_no " +
                        "FROM presale_project" + where +
                        " ORDER BY issue_date DESC, id DESC LIMIT ? OFFSET ?",
                append(args, pageSize(size), offset(page, size)));
        return new PageResult<Map<String, Object>>(rows, total, page, pageSize(size));
    }

    public PageResult<Map<String, Object>> referencePrices(String city, String district, String keyword,
                                                           int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        appendCity(where, args, city);
        appendDistrict(where, args, district);
        appendKeyword(where, args, keyword, "project_name", "street");
        long total = countWithArgs("SELECT COUNT(*) FROM reference_price_api" + where, args);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, city, project_name, district, street, price FROM reference_price_api" + where +
                        " ORDER BY price DESC, id ASC LIMIT ? OFFSET ?",
                append(args, pageSize(size), offset(page, size)));
        return new PageResult<Map<String, Object>>(rows, total, page, pageSize(size));
    }

    public PageResult<Map<String, Object>> propertyEvaluations(String city, String keyword, String level,
                                                               int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE 1=1");
        List<Object> args = new ArrayList<Object>();
        appendCity(where, args, city);
        if (hasText(level)) {
            where.append(" AND level = ?");
            args.add(level.trim());
        }
        if (hasText(keyword)) {
            where.append(" AND company_name LIKE ?");
            args.add("%" + keyword.trim() + "%");
        }
        long total = countWithArgs("SELECT COUNT(*) FROM property_service_evaluation" + where, args);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, city, company_name, company_code, rank_no, level, total_score " +
                        "FROM property_service_evaluation" + where +
                        " ORDER BY total_score DESC, id ASC LIMIT ? OFFSET ?",
                append(args, pageSize(size), offset(page, size)));
        return new PageResult<Map<String, Object>>(rows, total, page, pageSize(size));
    }

    public PageResult<Map<String, Object>> transactions(String city, String metric, String district,
                                                        String category, String areaType,
                                                        String fromDate, String toDate,
                                                        int page, int size) {
        StringBuilder where = new StringBuilder(" WHERE source_dataset = ?");
        List<Object> args = new ArrayList<Object>();
        args.add(transactionSource(metric));
        appendCity(where, args, city);
        appendTransactionFilters(where, args, metric, district, category, areaType, fromDate, toDate);
        long total = countWithArgs("SELECT COUNT(*) FROM housing_transaction_daily" + where, args);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, city, source_dataset, stat_date, district, category, area_type, " +
                        "transaction_area, transaction_count, supply_area, supply_count " +
                        "FROM housing_transaction_daily" + where +
                        " ORDER BY stat_date DESC, district ASC, category ASC, area_type ASC " +
                        "LIMIT ? OFFSET ?",
                append(args, pageSize(size), offset(page, size)));
        return new PageResult<Map<String, Object>>(rows, total, page, pageSize(size));
    }

    public Map<String, Object> transactionSummary(String city, String metric, String district,
                                                  String category, String areaType,
                                                  String fromDate, String toDate) {
        String source = transactionSource(metric);
        StringBuilder where = new StringBuilder(" WHERE source_dataset = ?");
        List<Object> args = new ArrayList<Object>();
        args.add(source);
        appendCity(where, args, city);
        appendTransactionFilters(where, args, metric, district, category, areaType, fromDate, toDate);

        Map<String, Object> totals = jdbcTemplate.queryForMap(
                "SELECT COUNT(*) AS rows_count, " +
                        "COALESCE(SUM(transaction_count),0) AS transaction_count, " +
                        "COALESCE(SUM(transaction_area),0) AS transaction_area, " +
                        "COALESCE(SUM(supply_count),0) AS supply_count, " +
                        "COALESCE(SUM(supply_area),0) AS supply_area, " +
                        "COUNT(DISTINCT stat_date) AS days " +
                        "FROM housing_transaction_daily" + where, args.toArray());

        List<Map<String, Object>> byCategory = jdbcTemplate.queryForList(
                "SELECT category, SUM(transaction_count) AS transaction_count, " +
                        "SUM(transaction_area) AS transaction_area FROM housing_transaction_daily" + where +
                        " AND category IS NOT NULL AND category <> '' AND category <> '全部' " +
                        "GROUP BY category ORDER BY transaction_count DESC", args.toArray());
        List<Map<String, Object>> byArea = jdbcTemplate.queryForList(
                "SELECT area_type, SUM(transaction_count) AS transaction_count, " +
                        "SUM(transaction_area) AS transaction_area FROM housing_transaction_daily" + where +
                        " AND area_type IS NOT NULL AND area_type <> '' " +
                        "GROUP BY area_type ORDER BY transaction_count DESC", args.toArray());
        List<Map<String, Object>> byDistrict = jdbcTemplate.queryForList(
                "SELECT district, SUM(transaction_count) AS transaction_count, " +
                        "SUM(transaction_area) AS transaction_area FROM housing_transaction_daily" + where +
                        " AND district NOT IN ('全市') GROUP BY district " +
                        "ORDER BY transaction_count DESC LIMIT 12", args.toArray());
        List<Map<String, Object>> byDate = jdbcTemplate.queryForList(
                "SELECT stat_date, SUM(transaction_count) AS transaction_count, " +
                        "SUM(transaction_area) AS transaction_area FROM housing_transaction_daily" + where +
                        " GROUP BY stat_date ORDER BY stat_date DESC LIMIT 30", args.toArray());

        Map<String, Object> latest = new LinkedHashMap<String, Object>();
        String latestDate = jdbcTemplate.queryForObject(
                "SELECT MAX(stat_date) FROM housing_transaction_daily" + where, String.class, args.toArray());
        if (latestDate != null) {
            List<Object> latestArgs = new ArrayList<Object>(args);
            latestArgs.add(latestDate);
            latest = jdbcTemplate.queryForMap(
                    "SELECT stat_date, COALESCE(SUM(transaction_count),0) AS transaction_count, " +
                            "COALESCE(SUM(transaction_area),0) AS transaction_area, " +
                            "COALESCE(SUM(supply_count),0) AS supply_count, " +
                            "COALESCE(SUM(supply_area),0) AS supply_area " +
                            "FROM housing_transaction_daily" + where + " AND stat_date = ?",
                    latestArgs.toArray());
        }

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("metric", metric);
        result.put("totals", totals);
        result.put("latest", latest);
        result.put("byCategory", byCategory);
        result.put("byArea", byArea);
        result.put("byDistrict", byDistrict);
        result.put("byDate", byDate);
        return result;
    }

    public Map<String, Object> dataQuality() {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        Map<String, Object> overview = buildSummary(null, null);
        result.put("facilities", overview.get("facilities"));
        result.put("updatedAt", overview.get("updatedAt"));
        Map<String, Object> duplicates = new LinkedHashMap<String, Object>();
        Long duplicateGroups = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM (SELECT name FROM bus_stop GROUP BY name HAVING COUNT(*) > 1) t",
                Long.class);
        Long duplicateRows = jdbcTemplate.queryForObject(
                "SELECT COALESCE(SUM(c - 1), 0) FROM (SELECT name, COUNT(*) c FROM bus_stop " +
                        "GROUP BY name HAVING COUNT(*) > 1) t", Long.class);
        duplicates.put("busStopDuplicateGroups", duplicateGroups == null ? 0 : duplicateGroups);
        duplicates.put("busStopDuplicateRows", duplicateRows == null ? 0 : duplicateRows);
        result.put("duplicates", duplicates);
        result.put("community", cityDistribution("community"));
        result.put("bank", cityDistribution("bank"));
        Long missingDistrict = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM community WHERE district IS NULL OR district = ''", Long.class);
        result.put("communityMissingDistrict", missingDistrict == null ? 0 : missingDistrict);
        List<Map<String, Object>> gaps = new ArrayList<Map<String, Object>>();
        for (FacilityConfig config : FACILITIES) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT id, name, " + config.addressColumn + " AS address, district FROM " +
                            config.table + " WHERE lng IS NULL ORDER BY id LIMIT 4");
            for (Map<String, Object> row : rows) {
                Map<String, Object> item = new LinkedHashMap<String, Object>();
                item.put("type", config.type);
                item.put("label", config.label);
                item.put("id", row.get("id"));
                item.put("name", row.get("name"));
                item.put("address", row.get("address"));
                item.put("district", row.get("district"));
                gaps.add(item);
            }
        }
        result.put("gaps", gaps);
        result.put("workedAt", System.currentTimeMillis());
        return result;
    }

    public PageResult<Map<String, Object>> geocodeGaps(String type, String city, int page, int size) {
        int safeSize = pageSize(size);
        List<FacilityConfig> configs = new ArrayList<FacilityConfig>();
        if (hasText(type)) {
            for (FacilityConfig config : FACILITIES) {
                if (config.type.equalsIgnoreCase(type.trim())) {
                    configs.add(config);
                }
            }
        } else {
            configs.addAll(FACILITIES);
        }
        if (configs.isEmpty()) {
            return new PageResult<Map<String, Object>>(new ArrayList<Map<String, Object>>(), 0,
                    Math.max(1, page), safeSize);
        }
        StringBuilder union = new StringBuilder();
        List<Object> args = new ArrayList<Object>();
        for (int index = 0; index < configs.size(); index++) {
            FacilityConfig config = configs.get(index);
            if (index > 0) {
                union.append(" UNION ALL ");
            }
            union.append("SELECT '").append(config.type).append("' AS type, '")
                    .append(config.label).append("' AS label, id, city, name, ")
                    .append(config.addressColumn).append(" AS address, district FROM ")
                    .append(config.table).append(" WHERE lng IS NULL");
            if (hasText(city)) {
                union.append(" AND city = ?");
                args.add(city.trim());
            }
        }
        long total = countWithArgs("SELECT COUNT(*) FROM (" + union + ") t", args);
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT * FROM (" + union + ") t ORDER BY type, id LIMIT ? OFFSET ?",
                append(args, safeSize, offset(page, size)));
        return new PageResult<Map<String, Object>>(rows, total, Math.max(1, page), safeSize);
    }

    public Map<String, Object> geocodeFacility(String type, Long id) {
        FacilityConfig config = facilityConfig(type);
        if (!config.type.equalsIgnoreCase(type == null ? "" : type.trim())) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "不支持的设施类型");
        }
        if (id == null || id <= 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "记录 ID 无效");
        }
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT id, name, " + config.addressColumn + " AS address, district, city FROM " +
                        config.table + " WHERE id = ?", id);
        if (rows.isEmpty()) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "记录不存在");
        }
        Map<String, Object> row = rows.get(0);
        String name = stringValue(row.get("name"));
        String address = stringValue(row.get("address"));
        String district = stringValue(row.get("district"));
        String city = stringValue(row.get("city"));
        if (city == null || city.isEmpty()) {
            city = "深圳";
        }
        String queryAddress = address;
        if (queryAddress == null || queryAddress.trim().isEmpty()) {
            queryAddress = name;
        }
        if (queryAddress == null || queryAddress.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "该记录没有可用于地理编码的地址");
        }
        queryAddress = queryAddress.trim();
        if (!queryAddress.startsWith("深圳") && !queryAddress.startsWith("广东")) {
            boolean addressHasDistrict = false;
            for (String districtName : new String[]{"福田", "罗湖", "南山", "盐田", "宝安", "龙岗", "龙华", "坪山", "光明", "大鹏"}) {
                if (queryAddress.startsWith(districtName + "区")) {
                    addressHasDistrict = true;
                    break;
                }
            }
            String prefix = "深圳市";
            if (!addressHasDistrict && district != null && !district.isEmpty()) {
                prefix += district;
            }
            queryAddress = prefix + queryAddress;
        }
        Map<String, Object> geo = amapPoiClient.geocode(queryAddress, city);
        BigDecimal lng = (BigDecimal) geo.get("lng");
        BigDecimal lat = (BigDecimal) geo.get("lat");
        if (lng == null || lat == null
                || lng.doubleValue() < 112.0 || lng.doubleValue() > 116.0
                || lat.doubleValue() < 21.5 || lat.doubleValue() > 24.0) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY, "高德返回的坐标不在深圳及临深范围内，已拒绝写入");
        }
        jdbcTemplate.update(
                "UPDATE " + config.table + " SET lng=?, lat=?, geocode_status='OK', geocoded_at=NOW() WHERE id=?",
                lng, lat, id);
        clearSummaryCache();
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("type", config.type);
        result.put("label", config.label);
        result.put("id", id);
        result.put("name", name);
        result.put("address", queryAddress);
        result.put("lng", lng);
        result.put("lat", lat);
        result.put("formattedAddress", geo.get("formattedAddress"));
        result.put("level", geo.get("level"));
        return result;
    }

    private String stringValue(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    public List<Map<String, Object>> mapFacilities(String type, String city,
                                                   double minLng, double maxLng,
                                                   double minLat, double maxLat, int limit) {
        FacilityConfig config = facilityConfig(type);
        int safeLimit = Math.min(1000, Math.max(1, limit));
        StringBuilder where = new StringBuilder(
                " WHERE lng IS NOT NULL AND lat IS NOT NULL AND lng BETWEEN ? AND ? AND lat BETWEEN ? AND ?");
        List<Object> args = new ArrayList<Object>();
        args.add(minLng);
        args.add(maxLng);
        args.add(minLat);
        args.add(maxLat);
        appendCity(where, args, city);
        args.add(safeLimit);
        return jdbcTemplate.queryForList(
                "SELECT id, city, name, district, " + config.addressColumn + " AS address, lng, lat " +
                        "FROM " + config.table + where + " ORDER BY id ASC LIMIT ?", args.toArray());
    }

    private List<Map<String, Object>> cityDistribution(String table) {
        return jdbcTemplate.queryForList(
                "SELECT city, COUNT(*) AS total FROM " + table +
                        " WHERE city IS NOT NULL AND city <> '' GROUP BY city ORDER BY total DESC");
    }

    public List<Map<String, Object>> cities(String scope) {
        List<String> tables = new ArrayList<String>();
        if ("facility".equalsIgnoreCase(scope)) {
            tables.addAll(Arrays.asList(CITY_TABLES).subList(0, 8));
        } else if ("housing".equalsIgnoreCase(scope)) {
            tables.addAll(Arrays.asList(CITY_TABLES).subList(8, CITY_TABLES.length));
        } else {
            tables.addAll(Arrays.asList(CITY_TABLES));
        }
        StringBuilder sql = new StringBuilder();
        for (int index = 0; index < tables.size(); index++) {
            if (index > 0) {
                sql.append(" UNION ALL ");
            }
            sql.append("SELECT city FROM ").append(tables.get(index))
                    .append(" WHERE city IS NOT NULL AND city <> ''");
        }
        String grouped = "SELECT city, COUNT(*) AS total FROM (" + sql + ") t " +
                "GROUP BY city ORDER BY total DESC";
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(grouped);
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("name", row.get("city"));
            item.put("total", toLong(row.get("total")));
            result.add(item);
        }
        return result;
    }

    public String latestUpdate(String city) {
        String condition = hasText(city) ? " WHERE city = ?" : "";
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder();
        for (int index = 0; index < CITY_TABLES.length; index++) {
            if (index > 0) {
                sql.append(" UNION ALL ");
            }
            sql.append("SELECT MAX(fetched_at) AS fetched_at FROM ").append(CITY_TABLES[index])
                    .append(condition);
            if (hasText(city)) {
                args.add(city.trim());
            }
        }
        String value = jdbcTemplate.queryForObject(
                "SELECT DATE_FORMAT(MAX(fetched_at), '%Y-%m-%d') FROM (" + sql + ") t",
                String.class, args.toArray());
        return value == null ? "" : value;
    }

    public List<String> districts(String city) {
        Set<String> values = new LinkedHashSet<String>();
        String[] tables = new String[]{
                "bus_stop", "village_rent_reference", "industrial_park_rent_reference",
                "presale_project", "reference_price_api", "community_health_station",
                "kindergarten", "school", "district_medical_institution"
        };
        String cityCondition = hasText(city) ? " AND city = ?" : "";
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder();
        for (int index = 0; index < tables.length; index++) {
            if (index > 0) {
                sql.append(" UNION ");
            }
            sql.append("SELECT district FROM ").append(tables[index])
                    .append(" WHERE district IS NOT NULL AND district <> ''").append(cityCondition);
            if (hasText(city)) {
                args.add(city.trim());
            }
        }
        for (Map<String, Object> row : jdbcTemplate.queryForList(sql.toString(), args.toArray())) {
            Object raw = row.values().iterator().next();
            if (raw == null) {
                continue;
            }
            String value = String.valueOf(raw).replace("区", "").trim();
            if (value.startsWith("深汕")) {
                value = "深汕";
            }
            if (value.startsWith("大鹏")) {
                value = "大鹏";
            }
            if (!value.isEmpty() && !"全市".equals(value)) {
                values.add(value);
            }
        }
        List<String> result = new ArrayList<String>();
        for (String district : PREFERRED_DISTRICT_ORDER) {
            if (values.remove(district)) {
                result.add(district);
            }
        }
        List<String> extras = new ArrayList<String>(values);
        extras.sort(String::compareTo);
        result.addAll(extras);
        return result;
    }

    private void appendTransactionFilters(StringBuilder where, List<Object> args, String metric,
                                          String district, String category, String areaType,
                                          String fromDate, String toDate) {
        if (hasText(district)) {
            if ("全市".equals(district)) {
                where.append(" AND district = ?");
                args.add("全市");
            } else {
                where.append(" AND (district = ? OR district = CONCAT(?, '区'))");
                args.add(district.trim());
                args.add(district.trim());
            }
        } else {
            // “全市”是原始数据中的汇总行，默认排除，避免与各区相加时重复计数。
            where.append(" AND district <> '全市'");
        }
        if (hasText(category)) {
            where.append(" AND category = ?");
            args.add(category.trim());
        } else if ("secondary".equalsIgnoreCase(metric)) {
            // 二手数据中的“全部”是汇总行，默认排除。
            where.append(" AND category IS NOT NULL AND category <> '' AND category <> '全部'");
        }
        if (hasText(areaType)) {
            where.append(" AND area_type = ?");
            args.add(areaType.trim());
        }
        if (hasText(fromDate)) {
            where.append(" AND stat_date >= ?");
            args.add(fromDate.trim());
        }
        if (hasText(toDate)) {
            where.append(" AND stat_date <= ?");
            args.add(toDate.trim());
        }
    }

    private String transactionSource(String metric) {
        if ("secondary".equalsIgnoreCase(metric)) {
            return "29200_01903513";
        }
        if ("area".equalsIgnoreCase(metric)) {
            return "29200_01903511";
        }
        return "29200_01903510";
    }

    private FacilityConfig facilityConfig(String type) {
        if (type != null) {
            for (FacilityConfig config : FACILITIES) {
                if (config.type.equalsIgnoreCase(type.trim())) {
                    return config;
                }
            }
        }
        return FACILITIES.get(0);
    }

    private void appendCity(StringBuilder where, List<Object> args, String city) {
        if (hasText(city)) {
            where.append(" AND city = ?");
            args.add(city.trim());
        }
    }

    private void appendDistrict(StringBuilder where, List<Object> args, String district) {
        if (hasText(district)) {
            where.append(" AND (district = ? OR district = CONCAT(?, '区') OR district LIKE CONCAT(?, '%'))");
            String value = district.trim().replace("区", "");
            args.add(value);
            args.add(value);
            args.add(value);
        }
    }

    private void appendKeyword(StringBuilder where, List<Object> args, String keyword, String... columns) {
        if (!hasText(keyword)) {
            return;
        }
        where.append(" AND (");
        for (int index = 0; index < columns.length; index++) {
            if (index > 0) {
                where.append(" OR ");
            }
            where.append(columns[index]).append(" LIKE ?");
            args.add("%" + keyword.trim() + "%");
        }
        where.append(")");
    }

    private long count(String table, String where, Object[] args) {
        Long value = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + where, Long.class, args);
        return value == null ? 0L : value;
    }

    private long countWithArgs(String sql, List<Object> args) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class, args.toArray());
        return value == null ? 0L : value;
    }

    private Object[] append(List<Object> args, Object... extra) {
        List<Object> values = new ArrayList<Object>(args);
        values.addAll(Arrays.asList(extra));
        return values.toArray();
    }

    private int pageSize(int size) {
        return Math.min(100, Math.max(1, size));
    }

    private int offset(int page, int size) {
        int safePage = Math.max(1, page);
        return (safePage - 1) * pageSize(size);
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private long toLong(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private static final class SummaryCacheEntry {
        private final Map<String, Object> value;
        private final long createdAt;

        private SummaryCacheEntry(Map<String, Object> value, long createdAt) {
            this.value = value;
            this.createdAt = createdAt;
        }
    }

    private static final class FacilityConfig {
        private final String type;
        private final String label;
        private final String table;
        private final String addressColumn;
        private final String extraColumns;

        private FacilityConfig(String type, String label, String table, String addressColumn,
                               String extraColumns) {
            this.type = type;
            this.label = label;
            this.table = table;
            this.addressColumn = addressColumn;
            this.extraColumns = extraColumns == null ? "" : extraColumns;
        }
    }
}
