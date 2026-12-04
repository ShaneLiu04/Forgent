package com.simon.agentcraft.abtest.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.abtest.entity.AbExperimentVariant;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * A/B 实验 Variant Mapper
 * 对应数据表: ab_experiment_variant
 */
@Mapper
public interface AbExperimentVariantMapper extends BaseMapper<AbExperimentVariant> {

    /**
     * 查询某个实验下所有激活的 variant
     */
    @Select("SELECT * FROM ab_experiment_variant WHERE experiment_id = #{experimentId} AND status = 'active'")
    List<AbExperimentVariant> selectActiveByExperimentId(@Param("experimentId") Long experimentId);
}
