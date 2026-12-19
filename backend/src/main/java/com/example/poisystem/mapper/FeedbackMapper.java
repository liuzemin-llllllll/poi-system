package com.example.poisystem.mapper;

import com.example.poisystem.entity.Feedback;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.util.List;

public interface FeedbackMapper {

    @Insert("INSERT INTO feedback(target_type,target_id,action_type,content,lng,lat,status,create_time) " +
            "VALUES(#{targetType},#{targetId},#{actionType},#{content},#{lng},#{lat},#{status},CURRENT_TIMESTAMP)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(Feedback feedback);

    @Select("SELECT * FROM feedback WHERE id=#{id}")
    Feedback selectById(@Param("id") Long id);

    @Update("UPDATE feedback SET status=#{status},audit_note=#{auditNote},audit_time=CURRENT_TIMESTAMP " +
            "WHERE id=#{id} AND status=0")
    int audit(@Param("id") Long id,
              @Param("status") Integer status,
              @Param("auditNote") String auditNote);

    @Select({"<script>",
            "SELECT * FROM feedback",
            "<where><if test='status != null'>AND status=#{status}</if></where>",
            "ORDER BY create_time DESC LIMIT #{limit} OFFSET #{offset}",
            "</script>"})
    List<Feedback> findPage(@Param("status") Integer status,
                            @Param("limit") int limit,
                            @Param("offset") int offset);

    @Select({"<script>",
            "SELECT COUNT(*) FROM feedback",
            "<where><if test='status != null'>AND status=#{status}</if></where>",
            "</script>"})
    long countPage(@Param("status") Integer status);

    @Select("SELECT COUNT(*) FROM feedback WHERE status=0")
    long countPending();
}

