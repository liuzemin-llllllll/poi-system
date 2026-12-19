package com.example.poisystem.mapper;

import com.example.poisystem.entity.QueryHot;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.util.List;

public interface QueryHotMapper {

    @Select("SELECT * FROM query_hot WHERE lng=#{lng} AND lat=#{lat} " +
            "AND target_type=#{targetType} LIMIT 1")
    QueryHot selectByGrid(@Param("lng") BigDecimal lng,
                          @Param("lat") BigDecimal lat,
                          @Param("targetType") Integer targetType);

    @Insert("INSERT INTO query_hot(lng,lat,target_type,query_count,last_query_time) " +
            "VALUES(#{lng},#{lat},#{targetType},1,CURRENT_TIMESTAMP)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(QueryHot hot);

    @Update("UPDATE query_hot SET query_count=query_count+1,last_query_time=CURRENT_TIMESTAMP WHERE id=#{id}")
    int increment(@Param("id") Long id);

    @Select("SELECT * FROM query_hot ORDER BY query_count DESC,last_query_time DESC LIMIT #{limit}")
    List<QueryHot> topHot(@Param("limit") int limit);
}
