package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.craft.planner.PlannerEvolutionLog;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * Planner 进化日志 Mapper
 */
@Mapper
public interface PlannerEvolutionLogMapper extends BaseMapper<PlannerEvolutionLog> {

    /**
     * 查询最近 N 条进化日志
     */
    @Select("SELECT * FROM planner_evolution_log ORDER BY create_time DESC LIMIT #{limit}")
    List<PlannerEvolutionLog> selectRecent(int limit);

    /**
     * 查询最新一条已应用的进化日志
     */
    @Select("SELECT * FROM planner_evolution_log WHERE status = 'APPLIED' ORDER BY create_time DESC LIMIT 1")
    PlannerEvolutionLog selectLatestApplied();
}
