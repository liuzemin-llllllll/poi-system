package com.example.poisystem.service;

import com.example.poisystem.dto.BankAdminRequest;
import com.example.poisystem.dto.CommunityAdminRequest;
import com.example.poisystem.entity.Bank;
import com.example.poisystem.entity.Community;
import com.example.poisystem.entity.DataUpdateLog;
import com.example.poisystem.exception.BusinessException;
import com.example.poisystem.mapper.BankMapper;
import com.example.poisystem.mapper.CommunityMapper;
import com.example.poisystem.mapper.DataUpdateLogMapper;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class DataAdminService {
    private final BankMapper bankMapper;
    private final CommunityMapper communityMapper;
    private final DataUpdateLogMapper updateLogMapper;
    private final JdbcTemplate jdbcTemplate;

    public DataAdminService(BankMapper bankMapper,
                            CommunityMapper communityMapper,
                            DataUpdateLogMapper updateLogMapper,
                            JdbcTemplate jdbcTemplate) {
        this.bankMapper = bankMapper;
        this.communityMapper = communityMapper;
        this.updateLogMapper = updateLogMapper;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional
    public Bank updateBank(Long id, BankAdminRequest request) {
        Bank bank = bankMapper.selectById(id);
        if (bank == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "银行网点不存在");
        }
        bank.setName(choose(request.getName(), bank.getName()));
        bank.setAddress(choose(request.getAddress(), bank.getAddress()));
        bank.setLng(request.getLng() == null ? bank.getLng() : request.getLng());
        bank.setLat(request.getLat() == null ? bank.getLat() : request.getLat());
        bank.setPhone(choose(request.getPhone(), bank.getPhone()));
        bank.setOpenTime(choose(request.getOpenTime(), bank.getOpenTime()));
        bank.setServiceType(choose(request.getServiceType(), bank.getServiceType()));
        bankMapper.updateAdmin(bank);
        writeLog(1, id, "ADMIN_UPDATE", "管理员人工维护银行信息");
        return bankMapper.selectById(id);
    }

    @Transactional
    public Community updateCommunity(Long id, CommunityAdminRequest request) {
        Community community = communityMapper.selectById(id);
        if (community == null) {
            throw new BusinessException(HttpStatus.NOT_FOUND, "小区不存在");
        }
        community.setName(choose(request.getName(), community.getName()));
        community.setAddress(choose(request.getAddress(), community.getAddress()));
        community.setLng(request.getLng() == null ? community.getLng() : request.getLng());
        community.setLat(request.getLat() == null ? community.getLat() : request.getLat());
        community.setBuildYear(request.getBuildYear() == null
                ? community.getBuildYear() : request.getBuildYear());
        if (request.getBuildYear() != null
                && !request.getBuildYear().equals(community.getBuildYear())) {
            community.setBuildYearSource("管理员人工维护");
        }
        community.setAvgPrice(request.getAvgPrice() == null
                ? community.getAvgPrice() : request.getAvgPrice());
        communityMapper.updateAdmin(community);
        writeLog(2, id, "ADMIN_UPDATE", "管理员人工维护小区信息");
        return communityMapper.selectById(id);
    }

    @Transactional
    public Map<String, Object> importCommunities(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "请选择 CSV 文件");
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 文件读取失败");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        String[] lines = content.split("\\r?\\n");
        int updated = 0;
        int skipped = 0;
        List<String> errors = new ArrayList<String>();
        for (int index = 0; index < lines.length; index++) {
            String line = lines[index].trim();
            if (line.isEmpty()) {
                continue;
            }
            if (index == 0 && line.toLowerCase().startsWith("name,")) {
                continue;
            }
            List<String> columns = parseCsvLine(line);
            if (columns.size() < 2) {
                skipped++;
                continue;
            }
            String name = columns.get(0).trim();
            String address = columns.get(1).trim();
            Community community = communityMapper.selectByNameAddr(name, address);
            if (community == null) {
                skipped++;
                if (errors.size() < 10) {
                    errors.add("未匹配：" + name + " / " + address);
                }
                continue;
            }
            Integer avgPrice = integerAt(columns, 2);
            Integer buildYear = integerAt(columns, 3);
            if (avgPrice != null) {
                community.setAvgPrice(avgPrice);
            }
            if (buildYear != null) {
                community.setBuildYear(buildYear);
            }
            communityMapper.updateAdmin(community);
            writeLog(2, community.getId(), "CSV_IMPORT", "批量导入小区均价/建成年份数据");
            updated++;
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("updated", updated);
        result.put("skipped", skipped);
        result.put("errors", errors);
        return result;
    }

    @Transactional
    public Map<String, Object> importReferencePrices(MultipartFile file) {
        List<String> lines = readCsvLines(file, "成交参考价 CSV");
        if (lines.size() <= 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 没有数据行");
        }
        List<String> header = parseCsvLine(lines.get(0));
        int nameIndex = columnIndex(header, "name", "项目名称", "小区名称");
        int districtIndex = columnIndex(header, "district", "行政区", "区属");
        int streetIndex = columnIndex(header, "street", "街道");
        int priceIndex = columnIndex(header, "avg_price", "成交参考价", "参考均价", "价格");
        if (nameIndex < 0 || priceIndex < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 缺少小区名称或参考均价列");
        }
        Map<String, List<CommunityRef>> communityRefs = loadCommunityRefs();
        List<Object[]> updates = new ArrayList<Object[]>();
        List<Long> matchedIds = new ArrayList<Long>();
        Set<Long> uniqueIds = new HashSet<Long>();
        int rows = 0;
        int skipped = 0;
        int ambiguous = 0;
        for (int index = 1; index < lines.size(); index++) {
            String line = lines.get(index).trim();
            if (line.isEmpty()) {
                continue;
            }
            rows++;
            List<String> columns = parseCsvLine(line);
            String name = valueAt(columns, nameIndex);
            String priceText = valueAt(columns, priceIndex);
            if (name == null || priceText == null) {
                skipped++;
                continue;
            }
            Integer avgPrice;
            try {
                avgPrice = new BigDecimal(priceText.replace(",", "")).intValue();
            } catch (NumberFormatException exception) {
                skipped++;
                continue;
            }
            String district = cleanValue(valueAt(columns, districtIndex));
            String street = cleanValue(valueAt(columns, streetIndex));
            CommunityRef target = resolveCommunity(
                    communityRefs.get(normalizeCommunityName(name)), district);
            if (target == AMBIGUOUS) {
                ambiguous++;
                continue;
            }
            if (target == null) {
                skipped++;
                continue;
            }
            updates.add(new Object[]{avgPrice, district, street, target.id});
            if (uniqueIds.add(target.id)) {
                matchedIds.add(target.id);
            }
        }
        if (!updates.isEmpty()) {
            jdbcTemplate.batchUpdate(
                    "UPDATE community SET avg_price=COALESCE(avg_price,?)," +
                            "district=COALESCE(district,?),street=COALESCE(street,?)," +
                            "update_time=CURRENT_TIMESTAMP WHERE id=?", updates);
            for (Long id : matchedIds) {
                writeLog(2, id, "PRICE_IMPORT", "导入深圳市住宅小区二手住房成交参考价格");
            }
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("rows", rows);
        result.put("matched", matchedIds.size());
        result.put("skipped", skipped);
        result.put("ambiguous", ambiguous);
        return result;
    }

    @Transactional
    public Map<String, Object> importRentReferences(MultipartFile file) {
        List<String> lines = readCsvLines(file, "租赁参考价 CSV");
        if (lines.size() <= 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 没有数据行");
        }
        List<String> header = parseCsvLine(lines.get(0));
        int nameIndex = columnIndex(header, "小区名称", "name");
        int lowIndex = columnIndex(header, "小区低密度租金", "low_density_rent");
        int multiIndex = columnIndex(header, "小区多层租金", "multi_storey_rent");
        int highIndex = columnIndex(header, "小区高层租金", "high_rise_rent");
        int addressIndex = columnIndex(header, "地址", "address");
        int districtIndex = columnIndex(header, "行政区", "district");
        int streetIndex = columnIndex(header, "街道", "street");
        int geometryIndex = columnIndex(header, "地理坐标", "geometry");
        if (nameIndex < 0 || (lowIndex < 0 && multiIndex < 0 && highIndex < 0)) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 缺少小区名称或租赁参考价列");
        }
        Map<String, List<CommunityRef>> communityRefs = loadCommunityRefs();
        Set<String> seenKeys = new HashSet<String>();
        List<Object[]> updates = new ArrayList<Object[]>();
        List<Long> updatedIds = new ArrayList<Long>();
        List<Object[]> inserts = new ArrayList<Object[]>();
        int rows = 0;
        int matched = 0;
        int inserted = 0;
        int skipped = 0;
        int ambiguous = 0;
        for (int index = 1; index < lines.size(); index++) {
            String line = lines.get(index).trim();
            if (line.isEmpty()) {
                continue;
            }
            rows++;
            List<String> columns = parseCsvLine(line);
            String name = valueAt(columns, nameIndex);
            if (name == null) {
                skipped++;
                continue;
            }
            name = cleanDisplayName(name);
            BigDecimal lowDensity = positiveOrNull(decimalAt(columns, lowIndex));
            BigDecimal multiStorey = positiveOrNull(decimalAt(columns, multiIndex));
            BigDecimal highRise = positiveOrNull(decimalAt(columns, highIndex));
            BigDecimal primary = firstPositive(highRise, multiStorey, lowDensity);
            if (primary == null) {
                skipped++;
                continue;
            }
            String district = cleanValue(valueAt(columns, districtIndex));
            String street = cleanValue(valueAt(columns, streetIndex));
            String address = valueAt(columns, addressIndex);
            String normalizedName = normalizeCommunityName(name);
            String seenKey = normalizedName + "|" + (district == null ? "" : district);
            if (!seenKeys.add(seenKey)) {
                skipped++;
                continue;
            }
            CommunityRef target = resolveCommunity(communityRefs.get(normalizedName), district);
            if (target == AMBIGUOUS) {
                ambiguous++;
                continue;
            }
            if (target != null) {
                updates.add(new Object[]{
                        primary, lowDensity, multiStorey, highRise, street, district,
                        address == null ? name : address, target.id
                });
                updatedIds.add(target.id);
                matched++;
                continue;
            }
            double[] lngLat = parseGeometryCenter(valueAt(columns, geometryIndex));
            if (lngLat == null) {
                skipped++;
                continue;
            }
            String sourcePoiId = "RENT-" + UUID.nameUUIDFromBytes(
                    (normalizedName + "|" + (district == null ? "" : district))
                            .getBytes(StandardCharsets.UTF_8));
            inserts.add(new Object[]{
                    name, address == null ? name : address, lngLat[0], lngLat[1],
                    primary, lowDensity, multiStorey, highRise, district, street,
                    "深圳市住建局租赁参考价", sourcePoiId
            });
            inserted++;
        }
        if (!updates.isEmpty()) {
            jdbcTemplate.batchUpdate(
                    "UPDATE community SET rent_unit_price=?,rent_low_density=?,rent_multi_storey=?," +
                            "rent_high_rise=?,street=COALESCE(?,street),district=COALESCE(?,district)," +
                            "address=CASE WHEN address IS NULL OR address='' THEN ? ELSE address END," +
                            "update_time=CURRENT_TIMESTAMP WHERE id=?", updates);
            for (Long id : updatedIds) {
                writeLog(2, id, "RENT_IMPORT", "导入深圳市小区租赁参考价格（元/㎡/月）");
            }
        }
        if (!inserts.isEmpty()) {
            jdbcTemplate.batchUpdate(
                    "INSERT INTO community(name,address,lng,lat,rent_unit_price,rent_low_density," +
                            "rent_multi_storey,rent_high_rise,district,street,source,source_poi_id," +
                            "create_time,update_time) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)",
                    inserts);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("rows", rows);
        result.put("matched", matched);
        result.put("inserted", inserted);
        result.put("skipped", skipped);
        result.put("ambiguous", ambiguous);
        result.put("communities", matched + inserted);
        return result;
    }

    private static class CommunityRef {
        private final Long id;
        private final String district;

        private CommunityRef(Long id, String district) {
            this.id = id;
            this.district = district;
        }
    }

    private static final CommunityRef AMBIGUOUS = new CommunityRef(-1L, null);

    private Map<String, List<CommunityRef>> loadCommunityRefs() {
        final Map<String, List<CommunityRef>> result = new HashMap<String, List<CommunityRef>>();
        jdbcTemplate.query("SELECT id,name,district FROM community", rs -> {
            String key = normalizeCommunityName(rs.getString("name"));
            if (key == null) {
                return;
            }
            List<CommunityRef> refs = result.get(key);
            if (refs == null) {
                refs = new ArrayList<CommunityRef>();
                result.put(key, refs);
            }
            refs.add(new CommunityRef(rs.getLong("id"), rs.getString("district")));
        });
        return result;
    }

    private Map<String, List<CommunityRef>> loadCommunityBaseRefs() {
        final Map<String, List<CommunityRef>> result = new HashMap<String, List<CommunityRef>>();
        jdbcTemplate.query("SELECT id,name,district FROM community", rs -> {
            String key = normalizeBuildYearName(rs.getString("name"));
            if (key == null) {
                return;
            }
            List<CommunityRef> refs = result.get(key);
            if (refs == null) {
                refs = new ArrayList<CommunityRef>();
                result.put(key, refs);
            }
            refs.add(new CommunityRef(rs.getLong("id"), rs.getString("district")));
        });
        return result;
    }

    private String normalizeBuildYearName(String name) {
        String normalized = normalizeCommunityName(name);
        if (normalized == null) {
            return null;
        }
        normalized = normalized.replaceAll("(施工总承包工程|机电总承包工程|总承包工程|工程|项目)$", "");
        normalized = normalized.replaceAll(
                "\\((?:第?[一二三四五六七八九十0-9]+期|[A-Za-z]区|[一二三四五六七八九十0-9]+、?[一二三四五六七八九十0-9]+区|商品住房|商务公寓|住宅|安居型商品房|公共租赁住房)\\)$",
                "");
        normalized = normalized.replaceAll("(\\d+栋|\\d+号楼|\\d+座)$", "");
        normalized = normalized.replaceAll("^深圳市", "");
        return normalized.isEmpty() ? null : normalized;
    }

    private Integer parseYear(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        if (text.length() < 4 || !text.substring(0, 4).matches("\\d{4}")) {
            return null;
        }
        int year = Integer.parseInt(text.substring(0, 4));
        return year >= 1900 && year <= 2100 ? year : null;
    }

    private CommunityRef resolveCommunity(List<CommunityRef> candidates, String district) {
        if (candidates == null || candidates.isEmpty()) {
            return null;
        }
        if (candidates.size() == 1) {
            CommunityRef only = candidates.get(0);
            if (district != null && only.district != null && !sameDistrict(district, only.district)) {
                return null;
            }
            return only;
        }
        CommunityRef exact = null;
        int exactCount = 0;
        for (CommunityRef candidate : candidates) {
            if (sameDistrict(district, candidate.district)) {
                exact = candidate;
                exactCount++;
            }
        }
        return exactCount == 1 ? exact : AMBIGUOUS;
    }

    private boolean sameDistrict(String left, String right) {
        String a = normalizeDistrict(left);
        String b = normalizeDistrict(right);
        return a != null && a.equals(b);
    }

    private String normalizeDistrict(String district) {
        String text = cleanValue(district);
        if (text == null) {
            return null;
        }
        return text.replace("新区", "").replace("区", "").trim();
    }

    private String normalizeCommunityName(String name) {
        if (name == null) {
            return null;
        }
        String normalized = name.replaceAll("\\s+", "")
                .replace('（', '(')
                .replace('）', ')')
                .trim();
        return normalized.isEmpty() ? null : normalized;
    }

    private String cleanDisplayName(String name) {
        return name == null ? null : name.replaceAll("\\s+([（(])", "$1").trim();
    }

    private String cleanValue(String value) {
        if (value == null) {
            return null;
        }
        String text = value.trim();
        return text.isEmpty() || "-".equals(text) ? null : text;
    }

    private BigDecimal positiveOrNull(BigDecimal value) {
        return value != null && value.compareTo(BigDecimal.ZERO) > 0 ? value : null;
    }

    private BigDecimal firstPositive(BigDecimal... values) {
        for (BigDecimal value : values) {
            if (value != null && value.compareTo(BigDecimal.ZERO) > 0) {
                return value;
            }
        }
        return null;
    }

    private double[] parseGeometryCenter(String hex) {
        byte[] bytes = hexToBytes(hex);
        if (bytes == null || bytes.length < 21) {
            return null;
        }
        try {
            ByteBuffer buffer = ByteBuffer.wrap(bytes);
            buffer.order(buffer.get() == 0 ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
            int type = buffer.getInt();
            if ((type & 0x20000000) != 0) {
                int srid = buffer.getInt();
                if (srid != 4547) {
                    return null;
                }
                type &= 0x0FFFFFFF;
            }
            double[] best = null;
            if (type == 6) {
                int count = buffer.getInt();
                for (int index = 0; index < count; index++) {
                    if (readSubType(buffer) != 3) {
                        return null;
                    }
                    double[] center = readPolygonCenter(buffer);
                    if (center != null && (best == null || center[2] > best[2])) {
                        best = center;
                    }
                }
            } else if (type == 3) {
                best = readPolygonCenter(buffer);
            }
            if (best == null) {
                return null;
            }
            return projectedToLngLat(best[0], best[1]);
        } catch (Exception exception) {
            return null;
        }
    }

    private int readSubType(ByteBuffer buffer) {
        byte order = buffer.get();
        buffer.order(order == 0 ? ByteOrder.BIG_ENDIAN : ByteOrder.LITTLE_ENDIAN);
        return buffer.getInt();
    }

    private double[] readPolygonCenter(ByteBuffer buffer) {
        int ringCount = buffer.getInt();
        double[] best = null;
        for (int ring = 0; ring < ringCount; ring++) {
            int pointCount = buffer.getInt();
            if (pointCount < 4) {
                buffer.position(buffer.position() + pointCount * 16);
                continue;
            }
            double[] xs = new double[pointCount];
            double[] ys = new double[pointCount];
            for (int point = 0; point < pointCount; point++) {
                xs[point] = buffer.getDouble();
                ys[point] = buffer.getDouble();
            }
            double area = 0;
            double centerX = 0;
            double centerY = 0;
            for (int point = 0; point < pointCount - 1; point++) {
                double cross = xs[point] * ys[point + 1] - xs[point + 1] * ys[point];
                area += cross;
                centerX += (xs[point] + xs[point + 1]) * cross;
                centerY += (ys[point] + ys[point + 1]) * cross;
            }
            area /= 2;
            if (Math.abs(area) < 1e-6) {
                if (best == null) {
                    double sumX = 0;
                    double sumY = 0;
                    for (int point = 0; point < pointCount - 1; point++) {
                        sumX += xs[point];
                        sumY += ys[point];
                    }
                    best = new double[]{
                            sumX / (pointCount - 1), sumY / (pointCount - 1), 0
                    };
                }
                continue;
            }
            double[] center = new double[]{
                    centerX / (6 * area), centerY / (6 * area), Math.abs(area)
            };
            if (best == null || center[2] > best[2]) {
                best = center;
            }
        }
        return best;
    }

    private double[] projectedToLngLat(double easting, double northing) {
        if (easting < 100000 || easting > 900000 || northing < 0 || northing > 10000000) {
            return null;
        }
        double a = 6378137.0;
        double f = 1 / 298.257222101;
        double e2 = 2 * f - f * f;
        double ep2 = e2 / (1 - e2);
        double lon0 = Math.toRadians(114.0);
        double falseEasting = 500000.0;
        double k0 = 1.0;
        double m = northing / k0;
        double mu = m / (a * (1 - e2 / 4 - 3 * e2 * e2 / 64 - 5 * e2 * e2 * e2 / 256));
        double e1 = (1 - Math.sqrt(1 - e2)) / (1 + Math.sqrt(1 - e2));
        double phi1 = mu
                + (3 * e1 / 2 - 27 * Math.pow(e1, 3) / 32) * Math.sin(2 * mu)
                + (21 * e1 * e1 / 16 - 55 * Math.pow(e1, 4) / 32) * Math.sin(4 * mu)
                + (151 * Math.pow(e1, 3) / 96) * Math.sin(6 * mu)
                + (1097 * Math.pow(e1, 4) / 512) * Math.sin(8 * mu);
        double c1 = ep2 * Math.pow(Math.cos(phi1), 2);
        double t1 = Math.pow(Math.tan(phi1), 2);
        double n1 = a / Math.sqrt(1 - e2 * Math.pow(Math.sin(phi1), 2));
        double r1 = a * (1 - e2)
                / Math.pow(1 - e2 * Math.pow(Math.sin(phi1), 2), 1.5);
        double d = (easting - falseEasting) / (n1 * k0);
        double phi = phi1 - (n1 * Math.tan(phi1) / r1)
                * (d * d / 2
                - (5 + 3 * t1 + 10 * c1 - 4 * c1 * c1 - 9 * ep2) * Math.pow(d, 4) / 24
                + (61 + 90 * t1 + 298 * c1 + 45 * t1 * t1 - 252 * ep2 - 3 * c1 * c1)
                * Math.pow(d, 6) / 720);
        double lam = lon0 + (d
                - (1 + 2 * t1 + c1) * Math.pow(d, 3) / 6
                + (5 - 2 * c1 + 28 * t1 - 3 * c1 * c1 + 8 * ep2 + 24 * t1 * t1)
                * Math.pow(d, 5) / 120) / Math.cos(phi1);
        return new double[]{Math.toDegrees(lam), Math.toDegrees(phi)};
    }

    private byte[] hexToBytes(String hex) {
        if (hex == null) {
            return null;
        }
        int length = hex.length();
        if ((length & 1) != 0) {
            return null;
        }
        byte[] data = new byte[length / 2];
        for (int index = 0; index < length; index += 2) {
            int high = Character.digit(hex.charAt(index), 16);
            int low = Character.digit(hex.charAt(index + 1), 16);
            if (high < 0 || low < 0) {
                return null;
            }
            data[index / 2] = (byte) ((high << 4) + low);
        }
        return data;
    }

    @Transactional
    public Map<String, Object> importPropertyProjects(MultipartFile file) {
        List<String> lines = readCsvLines(file, "物业项目 CSV");
        if (lines.size() <= 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 没有数据行");
        }
        List<String> header = parseCsvLine(lines.get(0));
        int nameIndex = columnIndex(header, "项目名称", "name");
        int codeIndex = columnIndex(header, "序号", "project_code");
        int typeIndex = columnIndex(header, "项目类型", "project_type");
        int companyIndex = columnIndex(header, "物业企业名称", "property_company");
        int districtIndex = columnIndex(header, "项目所属区", "district");
        if (nameIndex < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 缺少项目名称列");
        }
        Map<String, List<CommunityRef>> communityRefs = loadCommunityRefs();
        List<Object[]> rows = new ArrayList<Object[]>();
        List<Object[]> communityUpdates = new ArrayList<Object[]>();
        Set<Long> matched = new HashSet<Long>();
        int ambiguous = 0;
        for (int index = 1; index < lines.size(); index++) {
            String line = lines.get(index).trim();
            if (line.isEmpty()) {
                continue;
            }
            List<String> columns = parseCsvLine(line);
            String name = valueAt(columns, nameIndex);
            if (name == null) {
                continue;
            }
            String code = valueAt(columns, codeIndex);
            if (code == null) {
                code = "ROW-" + index;
            }
            String company = valueAt(columns, companyIndex);
            String district = cleanValue(valueAt(columns, districtIndex));
            CommunityRef target = resolveCommunity(
                    communityRefs.get(normalizeCommunityName(name)), district);
            if (target == AMBIGUOUS) {
                ambiguous++;
            }
            Long communityId = target == null || target == AMBIGUOUS ? null : target.id;
            rows.add(new Object[]{
                    code, name, valueAt(columns, typeIndex), district, company, communityId
            });
            if (communityId != null) {
                matched.add(communityId);
                if (company != null || district != null) {
                    communityUpdates.add(new Object[]{company, district, communityId});
                }
            }
        }
        jdbcTemplate.update("DELETE FROM property_project");
        jdbcTemplate.batchUpdate(
                "INSERT INTO property_project(project_code,project_name,project_type,district,property_company,community_id) " +
                        "VALUES(?,?,?,?,?,?)", rows);
        if (!communityUpdates.isEmpty()) {
            jdbcTemplate.batchUpdate(
                    "UPDATE community SET property_company=COALESCE(?,property_company), " +
                            "district=COALESCE(?,district) WHERE id=?", communityUpdates);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("imported", rows.size());
        result.put("matched", matched.size());
        result.put("ambiguous", ambiguous);
        return result;
    }

    @Transactional
    public Map<String, Object> importHousingListings(MultipartFile file) {
        List<String> lines = readCsvLines(file, "二手房源 CSV");
        if (lines.size() <= 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 没有数据行");
        }
        List<String> header = parseCsvLine(lines.get(0));
        int nameIndex = columnIndex(header, "项目名称", "name");
        int codeIndex = columnIndex(header, "房源编码", "listing_code");
        int addressIndex = columnIndex(header, "坐落", "address");
        int districtIndex = columnIndex(header, "区属", "district");
        int areaIndex = columnIndex(header, "面积", "area");
        int dateIndex = columnIndex(header, "发布日期", "publish_date");
        int agencyIndex = columnIndex(header, "代理中介名称", "agency");
        int usageIndex = columnIndex(header, "用途(小类)", "usage_type");
        if (nameIndex < 0 || codeIndex < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 缺少项目名称或房源编码列");
        }
        Map<String, List<CommunityRef>> communityRefs = loadCommunityRefs();
        List<Object[]> rows = new ArrayList<Object[]>();
        Set<Long> matched = new HashSet<Long>();
        Set<String> seenCodes = new HashSet<String>();
        int ambiguous = 0;
        for (int index = 1; index < lines.size(); index++) {
            String line = lines.get(index).trim();
            if (line.isEmpty()) {
                continue;
            }
            List<String> columns = parseCsvLine(line);
            String name = valueAt(columns, nameIndex);
            String code = valueAt(columns, codeIndex);
            if (name == null || code == null || !seenCodes.add(code)) {
                continue;
            }
            String district = cleanValue(valueAt(columns, districtIndex));
            CommunityRef target = resolveCommunity(
                    communityRefs.get(normalizeCommunityName(name)), district);
            if (target == AMBIGUOUS) {
                ambiguous++;
            }
            Long communityId = target == null || target == AMBIGUOUS ? null : target.id;
            if (communityId != null) {
                matched.add(communityId);
            }
            rows.add(new Object[]{
                    code, name, valueAt(columns, addressIndex), district,
                    decimalAt(columns, areaIndex), valueAt(columns, dateIndex),
                    valueAt(columns, agencyIndex), valueAt(columns, usageIndex), communityId
            });
        }
        jdbcTemplate.update("DELETE FROM housing_listing");
        jdbcTemplate.batchUpdate(
                "INSERT INTO housing_listing(listing_code,project_name,address,district,area,publish_date,agency,usage_type,community_id) " +
                        "VALUES(?,?,?,?,?,?,?,?,?)", rows);
        for (Long communityId : matched) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM housing_listing WHERE community_id=?", Integer.class, communityId);
            jdbcTemplate.update("UPDATE community SET listing_count=? WHERE id=?", count, communityId);
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("imported", rows.size());
        result.put("matched", matched.size());
        result.put("ambiguous", ambiguous);
        return result;
    }

    @Transactional
    public Map<String, Object> importBuildYears(MultipartFile file) {
        List<String> lines = readCsvLines(file, "竣工验收备案 CSV");
        if (lines.size() <= 1) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 没有数据行");
        }
        List<String> header = parseCsvLine(lines.get(0));
        int nameIndex = columnIndex(header, "project_name", "项目名称", "prj_log_name");
        int dateIndex = columnIndex(header, "log_date", "备案时间", "竣工时间");
        if (nameIndex < 0 || dateIndex < 0) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 缺少项目名称或备案时间列");
        }
        Map<String, List<CommunityRef>> communityRefs = loadCommunityRefs();
        Map<String, List<CommunityRef>> communityBaseRefs = loadCommunityBaseRefs();
        Map<Long, Integer> buildYears = new LinkedHashMap<Long, Integer>();
        int rows = 0;
        int skipped = 0;
        int ambiguous = 0;
        for (int index = 1; index < lines.size(); index++) {
            String line = lines.get(index).trim();
            if (line.isEmpty()) {
                continue;
            }
            rows++;
            List<String> columns = parseCsvLine(line);
            String projectName = valueAt(columns, nameIndex);
            Integer year = parseYear(valueAt(columns, dateIndex));
            if (projectName == null || year == null) {
                skipped++;
                continue;
            }
            CommunityRef target = resolveCommunity(
                    communityRefs.get(normalizeCommunityName(projectName)), null);
            if (target == AMBIGUOUS) {
                ambiguous++;
                continue;
            }
            if (target == null) {
                target = resolveCommunity(
                        communityBaseRefs.get(normalizeBuildYearName(projectName)), null);
            }
            if (target == AMBIGUOUS) {
                ambiguous++;
                continue;
            }
            if (target == null) {
                skipped++;
                continue;
            }
            Integer existing = buildYears.get(target.id);
            if (existing == null || year < existing) {
                buildYears.put(target.id, year);
            }
        }
        if (!buildYears.isEmpty()) {
            List<Object[]> updates = new ArrayList<Object[]>();
            for (Map.Entry<Long, Integer> entry : buildYears.entrySet()) {
                updates.add(new Object[]{entry.getValue(), "深圳市住建局竣工验收备案", entry.getKey()});
            }
            jdbcTemplate.batchUpdate(
                    "UPDATE community SET build_year=COALESCE(build_year,?)," +
                            "build_year_source=COALESCE(build_year_source,?)," +
                            "update_time=CURRENT_TIMESTAMP WHERE id=?", updates);
            for (Long id : buildYears.keySet()) {
                writeLog(2, id, "BUILD_YEAR_IMPORT", "导入深圳市住建局竣工验收备案年份");
            }
        }
        Map<String, Object> result = new LinkedHashMap<String, Object>();
        result.put("rows", rows);
        result.put("matched", buildYears.size());
        result.put("skipped", skipped);
        result.put("ambiguous", ambiguous);
        return result;
    }

    private List<String> readCsvLines(MultipartFile file, String label) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "请选择" + label + "文件");
        }
        String content;
        try {
            content = new String(file.getBytes(), StandardCharsets.UTF_8);
        } catch (Exception exception) {
            throw new BusinessException(HttpStatus.BAD_REQUEST, "CSV 文件读取失败");
        }
        if (content.startsWith("\uFEFF")) {
            content = content.substring(1);
        }
        List<String> lines = new ArrayList<String>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < content.length(); index++) {
            char ch = content.charAt(index);
            if (ch == '"') {
                current.append(ch);
                if (quoted && index + 1 < content.length() && content.charAt(index + 1) == '"') {
                    current.append('"');
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if ((ch == '\n' || ch == '\r') && !quoted) {
                if (ch == '\r' && index + 1 < content.length() && content.charAt(index + 1) == '\n') {
                    index++;
                }
                lines.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        if (current.length() > 0) {
            lines.add(current.toString());
        }
        return lines;
    }

    private int columnIndex(List<String> header, String... names) {
        for (int index = 0; index < header.size(); index++) {
            String column = header.get(index).trim();
            for (String name : names) {
                if (name.equalsIgnoreCase(column)) {
                    return index;
                }
            }
        }
        return -1;
    }

    private String valueAt(List<String> columns, int index) {
        if (index < 0 || index >= columns.size()) {
            return null;
        }
        String value = columns.get(index).replaceAll("\\s+", " ").trim();
        return value.isEmpty() ? null : value;
    }

    private List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<String>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int index = 0; index < line.length(); index++) {
            char ch = line.charAt(index);
            if (ch == '"') {
                if (quoted && index + 1 < line.length() && line.charAt(index + 1) == '"') {
                    current.append('"');
                    index++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ',' && !quoted) {
                result.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        result.add(current.toString());
        return result;
    }

    private BigDecimal decimalAt(List<String> columns, int index) {
        if (index >= columns.size()) {
            return null;
        }
        String value = columns.get(index).trim();
        if (value.isEmpty()) {
            return null;
        }
        try {
            return new BigDecimal(value);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Integer integerAt(List<String> columns, int index) {
        BigDecimal value = decimalAt(columns, index);
        return value == null ? null : value.intValue();
    }

    private String choose(String candidate, String current) {
        return candidate == null ? current : candidate.trim();
    }

    private void writeLog(int type, Long id, String operation, String summary) {
        DataUpdateLog log = new DataUpdateLog();
        log.setDataType(type);
        log.setDataId(id);
        log.setOperationType(operation);
        log.setSource("管理员");
        log.setChangeSummary(summary);
        updateLogMapper.insert(log);
    }
}

