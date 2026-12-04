package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.Craft;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Craft Mapper：任务工坊数据访问
 */
@Mapper
public interface CraftMapper extends BaseMapper<Craft> {

    @Select("SELECT * FROM craft WHERE user_id = #{userId} ORDER BY create_time DESC")
    List<Craft> selectByUserId(Long userId);

    @Select("SELECT * FROM craft WHERE craft_id = #{craftId}")
    Craft selectByCraftId(String craftId);
}
