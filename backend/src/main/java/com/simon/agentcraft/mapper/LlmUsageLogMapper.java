package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.LlmUsageLog;
import org.apache.ibatis.annotations.Mapper;

/**
 * LLM 调用日志 Mapper
 * 对应数据表: llm_usage_log
 */
@Mapper
public interface LlmUsageLogMapper extends BaseMapper<LlmUsageLog> {
}
