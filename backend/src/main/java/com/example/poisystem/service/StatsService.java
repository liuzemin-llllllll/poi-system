package com.example.poisystem.service;

import com.example.poisystem.dto.StatsResponse;
import com.example.poisystem.entity.QueryHot;
import com.example.poisystem.mapper.BankMapper;
import com.example.poisystem.mapper.CommunityMapper;
import com.example.poisystem.mapper.CrawlTaskMapper;
import com.example.poisystem.mapper.FeedbackMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class StatsService {
    private final BankMapper bankMapper;
    private final CommunityMapper communityMapper;
    private final FeedbackMapper feedbackMapper;
    private final CrawlTaskMapper crawlTaskMapper;
    private final QueryHotService queryHotService;
    private final JdbcTemplate jdbcTemplate;

    public StatsService(BankMapper bankMapper,
                        CommunityMapper communityMapper,
                        FeedbackMapper feedbackMapper,
                        CrawlTaskMapper crawlTaskMapper,
                        QueryHotService queryHotService,
                        JdbcTemplate jdbcTemplate) {
        this.bankMapper = bankMapper;
        this.communityMapper = communityMapper;
        this.feedbackMapper = feedbackMapper;
        this.crawlTaskMapper = crawlTaskMapper;
        this.queryHotService = queryHotService;
        this.jdbcTemplate = jdbcTemplate;
    }

    public StatsResponse overview() {
        Map<String, Long> bankTypes = new LinkedHashMap<String, Long>();
        List<Map<String, Object>> rows = bankMapper.countByServiceType();
        for (Map<String, Object> row : rows) {
            Object type = findValue(row, "service_type", "serviceType", "servicetype");
            Object total = findValue(row, "total");
            bankTypes.put(type == null ? "未分类" : String.valueOf(type),
                    total == null ? 0L : Long.parseLong(String.valueOf(total)));
        }
        return new StatsResponse(
                bankMapper.countAll(),
                communityMapper.countAll(),
                feedbackMapper.countPending(),
                crawlTaskMapper.countPending(),
                bankTypes,
                communityMapper.priceDistribution());
    }

    public List<QueryHot> hotspots(int limit) {
        return queryHotService.top(limit);
    }

    /**
     * 银行密度：按约 1 公里网格（2 位小数）聚合，供统计图表和热点分析使用。
     */
    public List<Map<String, Object>> bankDensity() {
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                "SELECT ROUND(lng,2) AS grid_lng, ROUND(lat,2) AS grid_lat, COUNT(*) AS total " +
                        "FROM bank WHERE lng IS NOT NULL AND lat IS NOT NULL " +
                        "GROUP BY ROUND(lng,2), ROUND(lat,2) " +
                        "ORDER BY total DESC, grid_lng ASC LIMIT 30");
        List<Map<String, Object>> result = new ArrayList<Map<String, Object>>();
        for (Map<String, Object> row : rows) {
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("lng", toDouble(findValue(row, "grid_lng", "gridLng")));
            item.put("lat", toDouble(findValue(row, "grid_lat", "gridLat")));
            item.put("total", toLong(findValue(row, "total")));
            result.add(item);
        }
        return result;
    }

    /**
     * 字段完整率：把“文档里说字段完整”变成可量化、可截图的接口证据。
     */
    public Map<String, Object> completeness() {
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("bank", tableCompleteness("bank", new String[][]{
                {"phone", "联系电话"},
                {"open_time", "营业时间"},
                {"service_type", "服务类型"},
                {"source_poi_id", "来源 POI ID"}
        }, null));
        result.put("community", tableCompleteness("community", new String[][]{
                {"build_year", "建成年份"},
                {"avg_price", "参考均价"},
                {"property_company", "物业公司"},
                {"source_poi_id", "来源 POI ID"}
        }, null));
        result.put("rentReference", tableCompleteness("community", new String[][]{
                {"rent_unit_price", "参考单价"},
                {"district", "所属区"},
                {"street", "街道"}
        }, null));
        return result;
    }

    private Map<String, Object> tableCompleteness(String table, String[][] columns, String where) {
        String condition = where == null || where.isEmpty() ? null : "(" + where + ")";
        long total = count("SELECT COUNT(*) FROM " + table
                + (condition == null ? "" : " WHERE " + condition));
        List<Map<String, Object>> fields = new ArrayList<Map<String, Object>>();
        for (String[] column : columns) {
            String presenceCondition = isNumericColumn(column[0])
                    ? column[0] + " IS NOT NULL"
                    : column[0] + " IS NOT NULL AND " + column[0] + " <> ''";
            String fullCondition = condition == null
                    ? presenceCondition : condition + " AND " + presenceCondition;
            long present = count("SELECT COUNT(*) FROM " + table
                    + " WHERE " + fullCondition);
            Map<String, Object> field = new LinkedHashMap<String, Object>();
            field.put("key", column[0]);
            field.put("label", column[1]);
            field.put("present", present);
            field.put("total", total);
            field.put("percent", total == 0 ? 0.0
                    : Math.round(present * 1000.0 / total) / 10.0);
            fields.add(field);
        }
        Map<String, Object> tableResult = new LinkedHashMap<String, Object>();
        tableResult.put("total", total);
        tableResult.put("fields", fields);
        return tableResult;
    }

    private boolean isNumericColumn(String column) {
        return "build_year".equals(column)
                || "avg_price".equals(column)
                || "rent_unit_price".equals(column);
    }

    private long count(String sql) {
        Long value = jdbcTemplate.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }

    private Object findValue(Map<String, Object> row, String... keys) {
        for (String key : keys) {
            Object value = row.get(key);
            if (value != null) {
                return value;
            }
        }
        return null;
    }

    private double toDouble(Object value) {
        return value instanceof Number ? ((Number) value).doubleValue() : 0.0;
    }

    private long toLong(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }
}
