package com.example.poisystem.service;

import com.example.poisystem.entity.Community;
import org.springframework.jdbc.core.BeanPropertyRowMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 购房顾问：把多轮对话中的区域、预算、面积、用途等条件逐步补齐，
 * 再基于已入库的小区与周边配套数据给出可解释的候选列表。
 * 只做条件筛选与事实展示，不预测房价、不编造学区或地铁结论。
 */
@Service
public class BuyingAdvisorService {
    private static final List<String> DISTRICTS = Arrays.asList(
            "福田", "罗湖", "南山", "盐田", "宝安", "龙岗", "龙华", "坪山", "光明", "大鹏");
    private static final Pattern UNIT_PRICE = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*万\\s*/\\s*(?:平|㎡|平方米)");
    private static final Pattern UNIT_PRICE_2 = Pattern.compile(
            "单价\\s*(\\d+(?:\\.\\d+)?)\\s*万");
    private static final Pattern TOTAL_PRICE = Pattern.compile(
            "总价\\s*(\\d+(?:\\.\\d+)?)\\s*万");
    private static final Pattern BUDGET = Pattern.compile(
            "预算\\s*(\\d+(?:\\.\\d+)?)\\s*万");
    private static final Pattern PRICE_RANGE = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*[-–—到至]\\s*(\\d+(?:\\.\\d+)?)\\s*万");
    private static final Pattern BARE_PRICE = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*万(?:\\s*(?:以下|以内|左右|上下))?");
    private static final Pattern AREA = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*(?:平|㎡|平方米)");
    private static final Pattern AREA_RANGE = Pattern.compile(
            "(\\d+(?:\\.\\d+)?)\\s*[-–—到至]\\s*(\\d+(?:\\.\\d+)?)\\s*(?:平|㎡|平方米)");
    private static final Pattern YEAR = Pattern.compile(
            "(19\\d{2}|20\\d{2})\\s*年?\\s*(后|以后|之后)");

    private final JdbcTemplate jdbcTemplate;
    private final FacilityService facilityService;

    public BuyingAdvisorService(JdbcTemplate jdbcTemplate, FacilityService facilityService) {
        this.jdbcTemplate = jdbcTemplate;
        this.facilityService = facilityService;
    }

    /**
     * @return null when this is not a home-buying conversation; otherwise a structured advisor reply.
     */
    public Map<String, Object> respond(String prompt, List<Map<String, String>> history) {
        String current = prompt == null ? "" : prompt.trim();
        if (isGeneralComparison(current)) {
            return null;
        }
        String historyText = collectUserText(history);
        boolean currentBuying = isBuyingText(current);
        boolean historyBuying = isBuyingText(historyText);
        if (!currentBuying && !(historyBuying && looksLikeFollowUp(current))) {
            return null;
        }

        String allText = historyText + " " + current;
        Preferences preferences = parse(allText, current);

        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("mode", "BUYING_ADVISOR");
        result.put("stage", "ask");
        result.put("preferences", preferences.toMap());

        if (!hasText(preferences.district) && !preferences.anyDistrict && preferences.maxUnitPrice == null
                && preferences.totalBudgetWan == null) {
            result.put("reply", "可以呀，我先帮你把范围收一下：想买深圳哪个区？预算大概是总价还是单价？");
            result.put("quickReplies", Arrays.asList(
                    "福田或南山", "总价 500 万以内", "单价 8 万/㎡以内", "我更看重学区"));
            return result;
        }
        if (!hasText(preferences.district) && !preferences.anyDistrict) {
            result.put("reply", "预算我记下了。区域上你更倾向哪里？福田、南山、宝安、龙岗都可以。");
            result.put("quickReplies", Arrays.asList("福田", "南山", "宝安", "龙岗", "先不限区域"));
            return result;
        }
        if (preferences.maxUnitPrice == null && preferences.totalBudgetWan == null) {
            result.put("reply", "区域是" + preferences.district + "。预算方面，你说的是总价还是单价？");
            result.put("quickReplies", Arrays.asList(
                    "总价 500 万以内", "总价 800 万以内", "单价 6 万/㎡以内", "单价 9 万/㎡以内"));
            return result;
        }
        if (preferences.maxUnitPrice == null && preferences.totalBudgetWan != null) {
            result.put("reply", "总价 " + preferences.totalBudgetWan + " 万，还需要一个面积才好换算单价。大概看多大面积？");
            result.put("quickReplies", Arrays.asList("70–90㎡", "90–120㎡", "120㎡以上", "按 90㎡ 估算"));
            return result;
        }

        List<Community> candidates = query(preferences);
        if (hasText(preferences.district)) {
            List<Community> matchedAddress = new ArrayList<Community>();
            for (Community community : candidates) {
                if (addressMatchesDistrict(community, preferences.district)) {
                    matchedAddress.add(community);
                }
            }
            if (!matchedAddress.isEmpty()) {
                candidates = matchedAddress;
            }
        }
        if (candidates.isEmpty()) {
            result.put("reply", "按 " + describe(preferences) + " 暂时没有匹配到小区。可以放宽区域或单价，或者告诉我更看重学区、通勤还是预算。");
            result.put("quickReplies", Arrays.asList("放宽单价", "换一个区", "要学区", "要近公交"));
            return result;
        }

        List<Map<String, Object>> recommendations = buildRecommendations(candidates, preferences);
        result.put("stage", "recommend");
        result.put("reply", buildReply(preferences, recommendations));
        result.put("recommendations", recommendations);
        result.put("quickReplies", Arrays.asList("对比前两个", "再便宜一点", "要学区", "要近公交", "为什么推荐"));
        if (current.contains("为什么") || current.contains("推荐理由")) {
            Map<String, Object> first = recommendations.get(0);
            result.put("stage", "explain");
            result.put("reply", "以「" + first.get("name") + "」为例，推荐依据是："
                    + String.join("；", (List<String>) first.get("reasons"))
                    + "。这些是已入库事实，不是预测；你可以继续让我对比或换条件。");
        }
        if (current.contains("对比") || current.contains("比较")) {
            result.put("stage", "compare");
            result.put("comparison", recommendations.subList(0, Math.min(2, recommendations.size())));
            result.put("reply", "我把前两个小区放在对比表里了。对比的是已入库的参考均价、建成年份和 1 公里内配套数量。");
        }
        return result;
    }

    private boolean addressMatchesDistrict(Community community, String district) {
        String address = community.getAddress() == null ? "" : community.getAddress();
        for (String name : DISTRICTS) {
            if (address.contains(name)) {
                return address.contains(district);
            }
        }
        return true;
    }

    private List<Community> query(Preferences preferences) {        StringBuilder sql = new StringBuilder(
                "SELECT * FROM community WHERE city='深圳' AND avg_price IS NOT NULL");
        List<Object> args = new ArrayList<Object>();
        if (hasText(preferences.district)) {
            sql.append(" AND (district = ? OR district = CONCAT(?, '区') OR address LIKE ?)");
            args.add(preferences.district);
            args.add(preferences.district);
            args.add("%" + preferences.district + "%");
        }
        if (preferences.maxUnitPrice != null) {
            sql.append(" AND avg_price <= ?");
            args.add(preferences.maxUnitPrice);
        }
        if (preferences.buildYearFrom != null) {
            sql.append(" AND build_year >= ?");
            args.add(preferences.buildYearFrom);
        }
        sql.append(" ORDER BY avg_price ASC LIMIT 40");
        return jdbcTemplate.query(sql.toString(),
                new BeanPropertyRowMapper<Community>(Community.class), args.toArray());
    }

    private List<Map<String, Object>> buildRecommendations(List<Community> candidates, Preferences preferences) {
        List<Map<String, Object>> rows = new ArrayList<Map<String, Object>>();
        int inspect = Math.min(12, candidates.size());
        for (int index = 0; index < inspect; index++) {
            Community community = candidates.get(index);
            Map<String, Long> counts = facilityService.countsForCommunity(community.getId(), 1000);
            Map<String, Object> item = new LinkedHashMap<String, Object>();
            item.put("id", community.getId());
            item.put("kind", "community");
            item.put("targetType", 2);
            item.put("name", community.getName());
            item.put("address", community.getAddress());
            item.put("district", community.getDistrict());
            item.put("avgPrice", community.getAvgPrice());
            item.put("buildYear", community.getBuildYear());
            item.put("propertyCompany", community.getPropertyCompany());
            item.put("rentUnitPrice", community.getRentUnitPrice());
            item.put("lng", community.getLng());
            item.put("lat", community.getLat());
            Map<String, Long> facilities = new LinkedHashMap<String, Long>();
            facilities.put("busStop", counts.get("bus_stop"));
            facilities.put("parking", counts.get("parking_lot"));
            facilities.put("healthStation", counts.get("community_health_station"));
            facilities.put("kindergarten", counts.get("kindergarten"));
            facilities.put("school", counts.get("school"));
            facilities.put("hospital", counts.get("district_medical_institution"));
            facilities.put("housingProject", counts.get("housing_project"));
            facilities.put("bank", counts.get("bank_reference"));
            item.put("facilities", facilities);
            item.put("reasons", reasons(community, facilities, preferences));
            item.put("_score", score(facilities, preferences));
            rows.add(item);
        }
        rows.sort((left, right) -> Double.compare(
                ((Number) right.get("_score")).doubleValue(),
                ((Number) left.get("_score")).doubleValue()));
        for (Map<String, Object> row : rows) {
            row.remove("_score");
        }
        return rows.size() > 5 ? new ArrayList<Map<String, Object>>(rows.subList(0, 5)) : rows;
    }

    private double score(Map<String, Long> facilities, Preferences preferences) {
        long bus = value(facilities, "busStop");
        long school = value(facilities, "school");
        long kindergarten = value(facilities, "kindergarten");
        long hospital = value(facilities, "hospital");
        if ("学区".equals(preferences.purpose)) {
            return school * 4.0 + kindergarten * 2.0 + bus * 0.05 + hospital * 0.2;
        }
        if ("通勤".equals(preferences.purpose)) {
            return bus * 2.0 + school * 0.5 + kindergarten * 0.5;
        }
        if ("养老".equals(preferences.purpose)) {
            return hospital * 3.0 + bus * 1.5 + kindergarten;
        }
        return bus * 0.2 + school + kindergarten * 0.8 + hospital * 0.4;
    }

    private List<String> reasons(Community community, Map<String, Long> facilities, Preferences preferences) {
        List<String> reasons = new ArrayList<String>();
        if (community.getAvgPrice() != null) {
            String price = "参考均价 " + Math.round(community.getAvgPrice() / 10000.0) + " 万/㎡";
            if (preferences.maxUnitPrice != null && community.getAvgPrice() <= preferences.maxUnitPrice) {
                price += "，在你给的单价范围内";
            }
            reasons.add(price);
        }
        if (community.getBuildYear() != null) {
            reasons.add("建成年份 " + community.getBuildYear());
        }
        long school = value(facilities, "school");
        long kindergarten = value(facilities, "kindergarten");
        long bus = value(facilities, "busStop");
        long hospital = value(facilities, "hospital");
        if (school > 0 || kindergarten > 0) {
            reasons.add("1 公里内学校 " + school + " 所、幼儿园 " + kindergarten + " 所");
        } else if ("学区".equals(preferences.purpose)) {
            reasons.add("1 公里内暂未匹配到学校，建议核实学区口径");
        }
        if (bus > 0) {
            reasons.add("1 公里内公交站 " + bus + " 个");
        }
        if (hospital > 0) {
            reasons.add("1 公里内医院/诊所 " + hospital + " 家");
        }
        if (community.getRentUnitPrice() != null) {
            reasons.add("官方租赁参考 " + community.getRentUnitPrice() + " 元/㎡/月");
        }
        return reasons;
    }

    private String buildReply(Preferences preferences, List<Map<String, Object>> recommendations) {
        StringBuilder reply = new StringBuilder();
        reply.append("按 ").append(describe(preferences)).append("，我筛选出 ")
                .append(recommendations.size()).append(" 个候选小区。");
        if (preferences.maxUnitPriceDerived) {
            reply.append("单价上限是按你给的总价和面积估算的，实际成交价仍需以合同为准。");
        }
        reply.append("下面展示的是参考均价和 1 公里内已入库的配套数量，点小区可以看地图或继续对比。");
        if ("通勤".equals(preferences.purpose)) {
            reply.append("当前系统接入的是公交站数据，地铁站点未单独接入，我不会把公交站说成地铁。");
        }
        return reply.toString();
    }

    private String describe(Preferences preferences) {
        List<String> parts = new ArrayList<String>();
        if (hasText(preferences.district)) {
            parts.add(preferences.district);
        } else if (preferences.anyDistrict) {
            parts.add("深圳不限区域");
        }
        if (preferences.maxUnitPrice != null) {
            parts.add("单价 ≤ " + trim(preferences.maxUnitPrice / 10000.0) + " 万/㎡");
        } else if (preferences.totalBudgetWan != null) {
            parts.add("总价 ≤ " + preferences.totalBudgetWan + " 万");
        }
        if (preferences.area != null) {
            parts.add(preferences.area + "㎡左右");
        }
        if (hasText(preferences.purpose)) {
            parts.add("更看重" + preferences.purpose);
        }
        return String.join("、", parts);
    }

    private Preferences parse(String text, String current) {
        Preferences preferences = new Preferences();
        int districtIndex = -1;
        for (String district : DISTRICTS) {
            int index = text.lastIndexOf(district);
            if (index > districtIndex) {
                districtIndex = index;
                preferences.district = district;
            }
        }
        if (text.contains("不限区域") || text.contains("区域不限")) {
            preferences.district = null;
            preferences.anyDistrict = true;
        }
        if (text.contains("学区") || text.contains("学位")) {
            preferences.purpose = "学区";
        } else if (text.contains("通勤") || text.contains("地铁") || text.contains("上班")) {
            preferences.purpose = "通勤";
        } else if (text.contains("投资")) {
            preferences.purpose = "投资";
        } else if (text.contains("养老")) {
            preferences.purpose = "养老";
        } else if (text.contains("自住") || text.contains("刚需") || text.contains("改善")) {
            preferences.purpose = "自住";
        }

        Matcher unit = UNIT_PRICE.matcher(text);
        if (unit.find()) {
            preferences.maxUnitPrice = (int) Math.round(Double.parseDouble(unit.group(1)) * 10000);
        } else {
            Matcher unit2 = UNIT_PRICE_2.matcher(text);
            if (unit2.find()) {
                preferences.maxUnitPrice = (int) Math.round(Double.parseDouble(unit2.group(1)) * 10000);
            }
        }
        Matcher total = TOTAL_PRICE.matcher(text);
        if (total.find()) {
            preferences.totalBudgetWan = (int) Math.round(Double.parseDouble(total.group(1)));
        } else {
            Matcher budget = BUDGET.matcher(text);
            if (budget.find()) {
                preferences.totalBudgetWan = (int) Math.round(Double.parseDouble(budget.group(1)));
            } else {
                Matcher range = PRICE_RANGE.matcher(text);
                if (range.find()) {
                    preferences.totalBudgetWan = (int) Math.round(Double.parseDouble(range.group(2)));
                }
            }
        }
        if (preferences.maxUnitPrice == null && preferences.totalBudgetWan == null) {
            Matcher bare = BARE_PRICE.matcher(text);
            Double bareValue = null;
            while (bare.find()) {
                bareValue = Double.parseDouble(bare.group(1));
            }
            if (bareValue != null) {
                preferences.totalBudgetWan = (int) Math.round(bareValue);
            }
        }
        Matcher areaRange = AREA_RANGE.matcher(text);
        if (areaRange.find()) {
            preferences.area = (int) Math.round(Double.parseDouble(areaRange.group(2)));
        } else {
            Matcher area = AREA.matcher(text);
            if (area.find()) {
                preferences.area = (int) Math.round(Double.parseDouble(area.group(1)));
            }
        }
        Matcher year = YEAR.matcher(text);
        if (year.find()) {
            preferences.buildYearFrom = Integer.parseInt(year.group(1));
        }

        if (preferences.maxUnitPrice == null && preferences.totalBudgetWan != null
                && preferences.area != null) {
            preferences.maxUnitPrice = (int) Math.round(
                    preferences.totalBudgetWan * 10000.0 / preferences.area);
            preferences.maxUnitPriceDerived = true;
        }

        if (current != null && (current.contains("再便宜") || current.contains("便宜一点"))) {
            if (preferences.maxUnitPrice != null) {
                preferences.maxUnitPrice = (int) Math.round(preferences.maxUnitPrice * 0.9);
            } else if (preferences.totalBudgetWan != null) {
                preferences.totalBudgetWan = (int) Math.round(preferences.totalBudgetWan * 0.9);
            }
        }
        return preferences;
    }

    private String collectUserText(List<Map<String, String>> history) {
        if (history == null || history.isEmpty()) {
            return "";
        }
        StringBuilder text = new StringBuilder();
        int start = Math.max(0, history.size() - 10);
        for (int index = start; index < history.size(); index++) {
            Map<String, String> item = history.get(index);
            if (item == null) {
                continue;
            }
            if ("user".equals(item.get("role")) && item.get("content") != null) {
                text.append(' ').append(item.get("content"));
            }
        }
        return text.toString();
    }

    private boolean isBuyingText(String text) {
        if (text == null) {
            return false;
        }
        return text.contains("买房") || text.contains("购房") || text.contains("看房")
                || text.contains("找房") || text.contains("房源") || text.contains("楼盘")
                || text.contains("小区") || text.contains("住宅") || text.contains("房价")
                || text.contains("均价") || text.contains("预算") || text.contains("总价")
                || text.contains("首付") || text.contains("单价") || text.contains("自住")
                || text.contains("投资") || text.contains("学区") || text.contains("学位")
                || text.contains("通勤") || text.contains("刚需") || text.contains("改善")
                || text.contains("三房") || text.contains("两房") || text.contains("对比前");
    }

    private boolean isGeneralComparison(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        if (text.contains("区别") || text.contains("有什么不同") || text.contains("是什么意思")
                || text.contains("怎么理解") || text.contains("如何理解") || text.contains("哪个好")
                || text.contains("注意什么") || text.contains("注意哪些") || text.contains("流程")
                || text.contains("政策") || text.contains("怎么选") || text.contains("如何选")) {
            return true;
        }
        return text.contains("还是")
                && (text.contains("买") || text.contains("租"))
                && !text.matches(".*\\d.*");
    }

    private boolean looksLikeFollowUp(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        return text.matches(".*(\\d+|万|平|㎡|福田|罗湖|南山|盐田|宝安|龙岗|龙华|坪山|光明|大鹏|学区|通勤|投资|自住|养老|对比|便宜|不限|为什么|推荐理由).*");
    }

    private long value(Map<String, Long> values, String key) {
        Long value = values.get(key);
        return value == null ? 0 : value;
    }

    private boolean hasText(String value) {
        return value != null && !value.trim().isEmpty();
    }

    private String trim(double value) {
        return value == Math.rint(value) ? String.valueOf((long) value) : String.format("%.1f", value);
    }

    private static final class Preferences {
        private String district;
        private String purpose;
        private Integer maxUnitPrice;
        private Integer totalBudgetWan;
        private Integer area;
        private Integer buildYearFrom;
        private boolean maxUnitPriceDerived;
        private boolean anyDistrict;

        private Map<String, Object> toMap() {
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("district", district);
            result.put("anyDistrict", anyDistrict);
            result.put("purpose", purpose);
            result.put("maxUnitPrice", maxUnitPrice);
            result.put("maxUnitPriceWan", maxUnitPrice == null ? null
                    : Math.round(maxUnitPrice / 1000.0) / 10.0);
            result.put("totalBudgetWan", totalBudgetWan);
            result.put("area", area);
            result.put("buildYearFrom", buildYearFrom);
            return result;
        }
    }
}
