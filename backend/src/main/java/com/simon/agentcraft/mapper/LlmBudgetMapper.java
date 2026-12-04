package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.LlmBudget;
import org.apache.ibatis.annotations.Mapper;

/**
 * LLM 预算 Mapper
 * 对应数据表: llm_budget
 */
@Mapper
public interface LlmBudgetMapper extends BaseMapper<LlmBudget> {
}
