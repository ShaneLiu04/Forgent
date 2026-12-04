package com.simon.agentcraft.abtest.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.abtest.entity.AbExperiment;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * A/B 实验主表 Mapper
 * 对应数据表: ab_experiment
 */
@Mapper
public interface AbExperimentMapper extends BaseMapper<AbExperiment> {

    /**
     * 查询指定类型、处于运行状态且未删除的实验列表
     */
    @Select("SELECT * FROM ab_experiment WHERE type = #{type} AND status = 'running' AND deleted = 0")
    List<AbExperiment> selectRunningByType(@Param("type") String type);
}
