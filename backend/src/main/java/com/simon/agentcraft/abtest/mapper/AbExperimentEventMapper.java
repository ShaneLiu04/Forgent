package com.simon.agentcraft.abtest.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.abtest.entity.AbExperimentEvent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;
import java.util.Map;

/**
 * A/B 实验事件 Mapper
 * 对应数据表: ab_experiment_event
 */
@Mapper
public interface AbExperimentEventMapper extends BaseMapper<AbExperimentEvent> {

    /**
     * 按 variant 聚合指标：事件数、平均值、最小值、最大值
     */
    @Select("""
            SELECT variant_id as variantId, event_type as eventType,
                   COUNT(*) as count, AVG(event_value) as avgValue,
                   MIN(event_value) as minValue, MAX(event_value) as maxValue
            FROM ab_experiment_event
            WHERE experiment_id = #{experimentId}
            GROUP BY variant_id, event_type
            """)
    List<Map<String, Object>> aggregateByVariant(@Param("experimentId") Long experimentId);

    /**
     * 按 variant 与 feedback value 统计数量
     */
    @Select("""
            SELECT variant_id as variantId, event_value as rating, COUNT(*) as count
            FROM ab_experiment_event
            WHERE experiment_id = #{experimentId} AND event_type = 'feedback'
            GROUP BY variant_id, event_value
            """)
    List<Map<String, Object>> aggregateFeedbackByVariant(@Param("experimentId") Long experimentId);
}
