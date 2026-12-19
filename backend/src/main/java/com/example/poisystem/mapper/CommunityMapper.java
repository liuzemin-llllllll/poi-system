package com.example.poisystem.mapper;

import com.example.poisystem.entity.Community;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface CommunityMapper {

    @Insert("INSERT INTO community(city,name,address,lng,lat,build_year,build_year_source,avg_price,rent_unit_price," +
            "rent_low_density,rent_multi_storey,rent_high_rise,district,street,property_company," +
            "listing_count,source,source_poi_id,last_seen_at,create_time,update_time) " +
            "VALUES(COALESCE(#{city},'深圳'),#{name},#{address},#{lng},#{lat},#{buildYear},#{buildYearSource},#{avgPrice},#{rentUnitPrice}," +
            "#{rentLowDensity},#{rentMultiStorey},#{rentHighRise},#{district},#{street}," +
            "#{propertyCompany},COALESCE(#{listingCount},0),#{source},#{sourcePoiId},CURRENT_TIMESTAMP," +
            "CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Community community);

    @Select("SELECT * FROM community WHERE source=#{source} AND source_poi_id=#{sourcePoiId} LIMIT 1")
    Community selectBySourcePoiId(@Param("source") String source, @Param("sourcePoiId") String sourcePoiId);

    @Select("SELECT * FROM community WHERE name=#{name} AND address=#{address} LIMIT 1")
    Community selectByNameAddr(@Param("name") String name, @Param("address") String address);

    @Select("SELECT * FROM community WHERE name=#{name} ORDER BY id LIMIT 1")
    Community selectByName(@Param("name") String name);

    @Select("SELECT * FROM community WHERE id=#{id}")
    Community selectById(@Param("id") Long id);

    @Update("UPDATE community SET name=#{name},address=#{address},lng=#{lng},lat=#{lat}," +
            "source=#{source},source_poi_id=#{sourcePoiId},last_seen_at=CURRENT_TIMESTAMP," +
            "update_time=CURRENT_TIMESTAMP WHERE id=#{id}")
    int update(Community community);

    @Update("UPDATE community SET name=#{name},address=#{address},lng=#{lng},lat=#{lat}," +
            "build_year=#{buildYear},build_year_source=#{buildYearSource},avg_price=#{avgPrice}," +
            "rent_unit_price=#{rentUnitPrice},rent_low_density=#{rentLowDensity}," +
            "rent_multi_storey=#{rentMultiStorey},rent_high_rise=#{rentHighRise}," +
            "district=#{district},street=#{street}," +
            "property_company=#{propertyCompany},listing_count=#{listingCount}," +
            "update_time=CURRENT_TIMESTAMP WHERE id=#{id}")
    int updateAdmin(Community community);

    @Select({"<script>",
            "SELECT * FROM community",
            "<where>",
            "<if test='keyword != null and keyword != \"\"'>AND (name LIKE CONCAT('%',#{keyword},'%') OR address LIKE CONCAT('%',#{keyword},'%') OR district LIKE CONCAT('%',#{keyword},'%') OR street LIKE CONCAT('%',#{keyword},'%'))</if>",
            "<if test='minPrice != null'>AND avg_price &gt;= #{minPrice}</if>",
            "<if test='maxPrice != null'>AND avg_price &lt;= #{maxPrice}</if>",
            "<if test='buildYearFrom != null'>AND build_year &gt;= #{buildYearFrom}</if>",
            "<if test='buildYearTo != null'>AND build_year &lt;= #{buildYearTo}</if>",
            "<if test='minLng != null and maxLng != null'>AND lng BETWEEN #{minLng} AND #{maxLng}</if>",
            "<if test='minLat != null and maxLat != null'>AND lat BETWEEN #{minLat} AND #{maxLat}</if>",
            "</where>",
            "ORDER BY ${orderBy} LIMIT #{limit} OFFSET #{offset}",
            "</script>"})
    List<Community> findPage(@Param("keyword") String keyword,
                             @Param("minPrice") Integer minPrice,
                             @Param("maxPrice") Integer maxPrice,
                             @Param("buildYearFrom") Integer buildYearFrom,
                             @Param("buildYearTo") Integer buildYearTo,
                             @Param("minLng") BigDecimal minLng,
                             @Param("maxLng") BigDecimal maxLng,
                             @Param("minLat") BigDecimal minLat,
                             @Param("maxLat") BigDecimal maxLat,
                             @Param("orderBy") String orderBy,
                             @Param("limit") int limit,
                             @Param("offset") int offset);

    @Select({"<script>",
            "SELECT COUNT(*) FROM community",
            "<where>",
            "<if test='keyword != null and keyword != \"\"'>AND (name LIKE CONCAT('%',#{keyword},'%') OR address LIKE CONCAT('%',#{keyword},'%') OR district LIKE CONCAT('%',#{keyword},'%') OR street LIKE CONCAT('%',#{keyword},'%'))</if>",
            "<if test='minPrice != null'>AND avg_price &gt;= #{minPrice}</if>",
            "<if test='maxPrice != null'>AND avg_price &lt;= #{maxPrice}</if>",
            "<if test='buildYearFrom != null'>AND build_year &gt;= #{buildYearFrom}</if>",
            "<if test='buildYearTo != null'>AND build_year &lt;= #{buildYearTo}</if>",
            "<if test='minLng != null and maxLng != null'>AND lng BETWEEN #{minLng} AND #{maxLng}</if>",
            "<if test='minLat != null and maxLat != null'>AND lat BETWEEN #{minLat} AND #{maxLat}</if>",
            "</where>",
            "</script>"})
    long countPage(@Param("keyword") String keyword,
                   @Param("minPrice") Integer minPrice,
                   @Param("maxPrice") Integer maxPrice,
                   @Param("buildYearFrom") Integer buildYearFrom,
                   @Param("buildYearTo") Integer buildYearTo,
                   @Param("minLng") BigDecimal minLng,
                   @Param("maxLng") BigDecimal maxLng,
                   @Param("minLat") BigDecimal minLat,
                   @Param("maxLat") BigDecimal maxLat);

    @Select("SELECT * FROM community ORDER BY update_time DESC LIMIT #{limit}")
    List<Community> selectAll(@Param("limit") int limit);

    @Select("SELECT COUNT(*) FROM community")
    long countAll();

    @Select("SELECT * FROM (" +
            "SELECT community.*, " +
            "(6371000 * 2 * ASIN(SQRT(POWER(SIN(RADIANS(lat-#{lat})/2),2) + " +
            "COS(RADIANS(#{lat})) * COS(RADIANS(lat)) * POWER(SIN(RADIANS(lng-#{lng})/2),2)))) AS distance_meters " +
            "FROM community WHERE lng IS NOT NULL AND lat IS NOT NULL" +
            ") nearby WHERE distance_meters <= #{radius} ORDER BY distance_meters ASC LIMIT #{limit}")
    List<Map<String, Object>> findNearby(@Param("lng") BigDecimal lng,
                                         @Param("lat") BigDecimal lat,
                                         @Param("radius") int radius,
                                         @Param("limit") int limit);

    @Select("SELECT CASE " +
            "WHEN avg_price < 30000 THEN '3万以下' " +
            "WHEN avg_price < 60000 THEN '3-6万' " +
            "WHEN avg_price < 100000 THEN '6-10万' " +
            "ELSE '10万以上' END AS price_range, COUNT(*) AS total " +
            "FROM community WHERE avg_price IS NOT NULL GROUP BY CASE " +
            "WHEN avg_price < 30000 THEN '3万以下' " +
            "WHEN avg_price < 60000 THEN '3-6万' " +
            "WHEN avg_price < 100000 THEN '6-10万' " +
            "ELSE '10万以上' END")
    List<Map<String, Object>> priceDistribution();
}

