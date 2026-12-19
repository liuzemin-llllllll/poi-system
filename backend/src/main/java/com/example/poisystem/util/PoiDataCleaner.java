package com.example.poisystem.util;

import java.util.regex.Pattern;

public final class PoiDataCleaner {
    private static final Pattern RESIDENTIAL_NAME = Pattern.compile(
            ".*(小区|花园|公寓|家园|苑|园|庭|村|社区|宿舍|府|公馆|名邸|新村|华府|雅居|坊).*");
    private static final Pattern COMMERCIAL_NAME = Pattern.compile(
            ".*(中心城|体验店|律师事务所|商务中心|写字楼|购物中心|商场|广场|大厦|酒店|宾馆|旅馆|香格里拉|公司|门店|商铺|咨询|银行).*");
    private static final Pattern BANK_NAME = Pattern.compile(
            ".*(银行|信用社|农商行|农信社|储蓄所|ATM|自动柜员机).*",
            Pattern.CASE_INSENSITIVE);

    private PoiDataCleaner() {
    }

    public static boolean isBankPoi(AmapPoi poi) {
        if (poi == null || isBlank(poi.getName())) {
            return false;
        }
        String type = poi.getType() == null ? "" : poi.getType();
        return type.contains("银行")
                || type.contains("自动提款机")
                || BANK_NAME.matcher(poi.getName()).matches();
    }

    public static boolean isResidentialCommunity(AmapPoi poi) {
        if (poi == null || isBlank(poi.getName())) {
            return false;
        }
        String name = poi.getName().trim();
        String type = poi.getType() == null ? "" : poi.getType();
        return type.contains("住宅")
                && RESIDENTIAL_NAME.matcher(name).matches()
                && !COMMERCIAL_NAME.matcher(name).matches();
    }

    public static String bankServiceType(AmapPoi poi) {
        String type = poi == null || poi.getType() == null ? "" : poi.getType();
        String name = poi == null || poi.getName() == null ? "" : poi.getName();
        if (type.contains("自动提款机") || name.toUpperCase().contains("ATM")) {
            return "ATM";
        }
        return "综合银行";
    }

    private static boolean isBlank(String value) {
        return value == null || value.trim().isEmpty();
    }
}

