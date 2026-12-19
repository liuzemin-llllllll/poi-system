package com.example.poisystem.util;

import com.example.poisystem.exception.BusinessException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class AmapPoiClient {
    private final ObjectMapper objectMapper;

    @Value("${app.amap.server-key:}")
    private String apiKey;

    @Value("${app.amap.api-url:https://restapi.amap.com/v3/place/around}")
    private String apiUrl;

    @Value("${app.amap.request-timeout-ms:8000}")
    private int timeoutMs;

    public AmapPoiClient(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public List<AmapPoi> search(BigDecimal lng, BigDecimal lat, int radius, String keyword) {
        return search(lng, lat, radius, keyword, null, 1, 25);
    }

    public List<AmapPoi> search(BigDecimal lng, BigDecimal lat, int radius,
                                String keyword, String typeCode) {
        return search(lng, lat, radius, keyword, typeCode, 1, 25);
    }

    public List<AmapPoi> search(BigDecimal lng, BigDecimal lat, int radius,
                                String keyword, String typeCode, int page, int pageSize) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "未配置 AMAP_SERVER_KEY，无法执行实时抓取；请配置后重试");
        }

        HttpURLConnection connection = null;
        try {
            String requestUrl = apiUrl
                    + "?key=" + encode(apiKey)
                    + "&location=" + encode(lng.toPlainString() + "," + lat.toPlainString())
                    + "&keywords=" + encode(keyword)
                    + "&radius=" + radius
                    + (typeCode == null || typeCode.trim().isEmpty()
                        ? "" : "&types=" + encode(typeCode))
                    + "&offset=" + pageSize
                    + "&page=" + page
                    + "&extensions=all&output=json";
            connection = (HttpURLConnection) new URL(requestUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "PoiSystem/1.0 (contest demo)");

            int responseCode = connection.getResponseCode();
            InputStream stream = responseCode >= 200 && responseCode < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();
            String body = readBody(stream);
            if (responseCode < 200 || responseCode >= 300) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY,
                        "高德接口返回 HTTP " + responseCode + "，请稍后重试");
            }

            JsonNode root = objectMapper.readTree(body);
            if (!"1".equals(root.path("status").asText())) {
                String info = root.path("info").asText("未知错误");
                throw new BusinessException(HttpStatus.BAD_GATEWAY, "高德接口调用失败：" + info);
            }

            JsonNode pois = root.path("pois");
            List<AmapPoi> result = new ArrayList<AmapPoi>();
            if (!pois.isArray()) {
                return result;
            }
            for (JsonNode node : pois) {
                String location = asText(node, "location");
                if (location == null || location.split(",").length != 2) {
                    continue;
                }
                String[] coordinates = location.split(",");
                try {
                    AmapPoi poi = new AmapPoi();
                    poi.setSourcePoiId(asText(node, "id"));
                    poi.setName(trimToNull(asText(node, "name")));
                    poi.setAddress(trimToNull(asText(node, "address")));
                    poi.setLng(new BigDecimal(coordinates[0]));
                    poi.setLat(new BigDecimal(coordinates[1]));
                    poi.setPhone(cleanArrayValue(node.path("tel")));
                    // 高德 extensions=all 时营业时间在 biz_ext.opentime2 / biz_ext.open_time，
                    // 部分版本也可能给 business_time，按优先级回退读取。
                    String openTime = cleanArrayValue(node.path("biz_ext").path("opentime2"));
                    if (openTime == null) {
                        openTime = cleanArrayValue(node.path("biz_ext").path("open_time"));
                    }
                    if (openTime == null) {
                        openTime = cleanArrayValue(node.path("business_time"));
                    }
                    poi.setOpenTime(openTime);
                    poi.setType(trimToNull(asText(node, "type")));
                    if (poi.getName() != null && poi.getAddress() != null) {
                        result.add(poi);
                    }
                } catch (NumberFormatException ignored) {
                    // A malformed coordinate must not stop the remaining batch.
                }
            }
            return result;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY,
                    "无法访问高德接口：" + exception.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    public Map<String, Object> geocode(String address, String city) {
        if (apiKey == null || apiKey.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.SERVICE_UNAVAILABLE,
                    "未配置 AMAP_SERVER_KEY，无法执行地理编码");
        }
        if (address == null || address.trim().isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "地址为空，无法地理编码");
        }
        HttpURLConnection connection = null;
        try {
            String requestUrl = "https://restapi.amap.com/v3/geocode/geo?key=" + encode(apiKey)
                    + "&address=" + encode(address.trim())
                    + (city == null || city.trim().isEmpty() ? "" : "&city=" + encode(city.trim()))
                    + "&output=json";
            connection = (HttpURLConnection) new URL(requestUrl).openConnection();
            connection.setRequestMethod("GET");
            connection.setConnectTimeout(timeoutMs);
            connection.setReadTimeout(timeoutMs);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "PoiSystem/1.0 (contest demo)");
            int responseCode = connection.getResponseCode();
            InputStream stream = responseCode >= 200 && responseCode < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();
            String body = readBody(stream);
            if (responseCode < 200 || responseCode >= 300) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY,
                        "高德地理编码返回 HTTP " + responseCode);
            }
            JsonNode root = objectMapper.readTree(body);
            if (!"1".equals(root.path("status").asText())) {
                throw new BusinessException(HttpStatus.BAD_GATEWAY,
                        "高德地理编码失败：" + root.path("info").asText("未知错误"));
            }
            JsonNode geocodes = root.path("geocodes");
            if (!geocodes.isArray() || geocodes.size() == 0) {
                throw new BusinessException(HttpStatus.NOT_FOUND, "高德未找到该地址的坐标");
            }
            JsonNode first = geocodes.get(0);
            String location = asText(first, "location");
            if (location == null || location.split(",").length != 2) {
                throw new BusinessException(HttpStatus.NOT_FOUND, "高德返回的坐标格式无效");
            }
            String[] coordinates = location.split(",");
            Map<String, Object> result = new LinkedHashMap<String, Object>();
            result.put("lng", new BigDecimal(coordinates[0]));
            result.put("lat", new BigDecimal(coordinates[1]));
            result.put("formattedAddress", asText(first, "formatted_address"));
            result.put("level", asText(first, "level"));
            return result;
        } catch (BusinessException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new BusinessException(HttpStatus.BAD_GATEWAY,
                    "无法访问高德地理编码接口：" + exception.getMessage());
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private String asText(JsonNode node, String field) {        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? null : value.asText();
    }

    private String cleanArrayValue(JsonNode value) {
        if (value == null || value.isNull()) {
            return null;
        }
        if (value.isArray()) {
            return value.size() == 0 ? null : trimToNull(value.get(0).asText());
        }
        return trimToNull(value.asText());
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() || "[]".equals(trimmed) ? null : trimmed;
    }

    private String readBody(InputStream stream) throws Exception {
        if (stream == null) {
            return "";
        }
        StringBuilder result = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(stream, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                result.append(line);
            }
        }
        return result.toString();
    }

    private String encode(String value) throws Exception {
        return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
    }
}

