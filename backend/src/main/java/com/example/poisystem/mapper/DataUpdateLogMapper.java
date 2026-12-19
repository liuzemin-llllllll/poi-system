package com.example.poisystem.mapper;

import com.example.poisystem.entity.DataUpdateLog;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Options;

public interface DataUpdateLogMapper {

    @Insert("INSERT INTO data_update_log(data_type,data_id,operation_type,source,change_summary,create_time) " +
            "VALUES(#{dataType},#{dataId},#{operationType},#{source},#{changeSummary},CURRENT_TIMESTAMP)")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(DataUpdateLog log);
}

