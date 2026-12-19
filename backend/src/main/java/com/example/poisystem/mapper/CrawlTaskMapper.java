package com.example.poisystem.mapper;

import com.example.poisystem.entity.CrawlTask;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface CrawlTaskMapper {

    @Insert("INSERT INTO crawl_task(center_lng,center_lat,radius,keyword,task_type,status,trigger_type,feedback_id," +
            "requested_count,inserted_count,updated_count,create_time) " +
            "VALUES(#{centerLng},#{centerLat},#{radius},#{keyword},#{taskType},#{status},#{triggerType},#{feedbackId}," +
            "#{requestedCount},#{insertedCount},#{updatedCount},CURRENT_TIMESTAMP)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(CrawlTask crawlTask);

    @Select("SELECT * FROM crawl_task WHERE id=#{id}")
    CrawlTask selectById(@Param("id") Long id);

    @Select("SELECT * FROM crawl_task ORDER BY create_time DESC LIMIT #{limit} OFFSET #{offset}")
    List<CrawlTask> findPage(@Param("limit") int limit, @Param("offset") int offset);

    @Select("SELECT COUNT(*) FROM crawl_task")
    long countAll();

    @Select("SELECT COUNT(*) FROM crawl_task WHERE status=0")
    long countPending();

    @Select("SELECT COUNT(*) FROM crawl_task WHERE center_lng=#{lng} AND center_lat=#{lat} " +
            "AND task_type=#{taskType} AND status IN (0,1)")
    long countActiveByGrid(@Param("lng") java.math.BigDecimal lng,
                           @Param("lat") java.math.BigDecimal lat,
                           @Param("taskType") int taskType);

    @Update("UPDATE crawl_task SET status=1,start_time=CURRENT_TIMESTAMP,error_message=NULL WHERE id=#{id} AND status=0")
    int markRunning(@Param("id") Long id);

    @Update("UPDATE crawl_task SET status=2,requested_count=#{requestedCount},inserted_count=#{insertedCount}," +
            "updated_count=#{updatedCount},finish_time=CURRENT_TIMESTAMP WHERE id=#{id}")
    int markSuccess(@Param("id") Long id,
                    @Param("requestedCount") int requestedCount,
                    @Param("insertedCount") int insertedCount,
                    @Param("updatedCount") int updatedCount);

    @Update("UPDATE crawl_task SET status=3,error_message=#{errorMessage},finish_time=CURRENT_TIMESTAMP WHERE id=#{id}")
    int markFailed(@Param("id") Long id, @Param("errorMessage") String errorMessage);
}

