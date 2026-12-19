package com.example.poisystem.mapper;

import com.example.poisystem.entity.Bank;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

public interface BankMapper {

    @Insert("INSERT INTO bank(city,name,address,lng,lat,phone,open_time,service_type,source,source_poi_id,last_seen_at,create_time,update_time) " +
            "VALUES(COALESCE(#{city},'深圳'),#{name},#{address},#{lng},#{lat},#{phone},#{openTime},#{serviceType},#{source},#{sourcePoiId},CURRENT_TIMESTAMP,CURRENT_TIMESTAMP,CURRENT_TIMESTAMP)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Bank bank);

    @Select("SELECT * FROM bank WHERE source=#{source} AND source_poi_id=#{sourcePoiId} LIMIT 1")
    Bank selectBySourcePoiId(@Param("source") String source, @Param("sourcePoiId") String sourcePoiId);

    @Select("SELECT * FROM bank WHERE name=#{name} AND address=#{address} LIMIT 1")
    Bank selectByNameAddr(@Param("name") String name, @Param("address") String address);

    @Select("SELECT * FROM bank WHERE id=#{id}")
    Bank selectById(@Param("id") Long id);

    @Update("UPDATE bank SET name=#{name},address=#{address},lng=#{lng},lat=#{lat},phone=#{phone}," +
            "open_time=#{openTime},service_type=#{serviceType},source=#{source},source_poi_id=#{sourcePoiId}," +
            "last_seen_at=CURRENT_TIMESTAMP,update_time=CURRENT_TIMESTAMP WHERE id=#{id}")
    int update(Bank bank);

    @Update("UPDATE bank SET name=#{name},address=#{address},lng=#{lng},lat=#{lat},phone=#{phone}," +
            "open_time=#{openTime},service_type=#{serviceType},update_time=CURRENT_TIMESTAMP WHERE id=#{id}")
    int updateAdmin(Bank bank);

    @Select({"<script>",
            "SELECT * FROM bank",
            "<where>",
            "<if test='keyword != null and keyword != \"\"'>AND (name LIKE CONCAT('%',#{keyword},'%') OR address LIKE CONCAT('%',#{keyword},'%'))</if>",
            "<if test='serviceType != null and serviceType != \"\"'>AND service_type=#{serviceType}</if>",
            "<if test='minLng != null and maxLng != null'>AND lng BETWEEN #{minLng} AND #{maxLng}</if>",
            "<if test='minLat != null and maxLat != null'>AND lat BETWEEN #{minLat} AND #{maxLat}</if>",
            "</where>",
            "ORDER BY ${orderBy} LIMIT #{limit} OFFSET #{offset}",
            "</script>"})
    List<Bank> findPage(@Param("keyword") String keyword,
                        @Param("serviceType") String serviceType,
                        @Param("minLng") BigDecimal minLng,
                        @Param("maxLng") BigDecimal maxLng,
                        @Param("minLat") BigDecimal minLat,
                        @Param("maxLat") BigDecimal maxLat,
                        @Param("orderBy") String orderBy,
                        @Param("limit") int limit,
                        @Param("offset") int offset);

    @Select({"<script>",
            "SELECT COUNT(*) FROM bank",
            "<where>",
            "<if test='keyword != null and keyword != \"\"'>AND (name LIKE CONCAT('%',#{keyword},'%') OR address LIKE CONCAT('%',#{keyword},'%'))</if>",
            "<if test='serviceType != null and serviceType != \"\"'>AND service_type=#{serviceType}</if>",
            "<if test='minLng != null and maxLng != null'>AND lng BETWEEN #{minLng} AND #{maxLng}</if>",
            "<if test='minLat != null and maxLat != null'>AND lat BETWEEN #{minLat} AND #{maxLat}</if>",
            "</where>",
            "</script>"})
    long countPage(@Param("keyword") String keyword,
                   @Param("serviceType") String serviceType,
                   @Param("minLng") BigDecimal minLng,
                   @Param("maxLng") BigDecimal maxLng,
                   @Param("minLat") BigDecimal minLat,
                   @Param("maxLat") BigDecimal maxLat);

    @Select("SELECT * FROM bank ORDER BY update_time DESC LIMIT #{limit}")
    List<Bank> selectAll(@Param("limit") int limit);

    @Select({"<script>",
            "SELECT * FROM (",
            "SELECT bank.*, ",
            "(6371000 * 2 * ASIN(SQRT(POWER(SIN(RADIANS(lat-#{lat})/2),2) + ",
            "COS(RADIANS(#{lat})) * COS(RADIANS(lat)) * POWER(SIN(RADIANS(lng-#{lng})/2),2)))) AS distance_meters ",
            "FROM bank WHERE lng IS NOT NULL AND lat IS NOT NULL",
            "<if test='serviceType != null and serviceType != \"\"'>AND service_type=#{serviceType}</if>",
            ") nearby WHERE distance_meters &lt;= #{radius} ORDER BY distance_meters ASC LIMIT #{limit}",
            "</script>"})
    List<Map<String, Object>> findNearby(@Param("lng") BigDecimal lng,
                                         @Param("lat") BigDecimal lat,
                                         @Param("radius") int radius,
                                         @Param("limit") int limit,
                                         @Param("serviceType") String serviceType);

    @Select("SELECT service_type AS service_type, COUNT(*) AS total FROM bank GROUP BY service_type")
    List<Map<String, Object>> countByServiceType();

    @Select("SELECT COUNT(*) FROM bank")
    long countAll();
}

