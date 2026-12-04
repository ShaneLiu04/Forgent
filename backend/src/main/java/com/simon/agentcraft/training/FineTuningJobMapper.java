package com.simon.agentcraft.training;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 微调任务 Mapper
 * <p>提供 FineTuningJob 的基础 CRUD 数据访问能力。</p>
 */
@Mapper
public interface FineTuningJobMapper extends BaseMapper<FineTuningJob> {
}
