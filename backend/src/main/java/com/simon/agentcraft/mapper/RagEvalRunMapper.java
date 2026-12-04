package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.RagEvalRun;
import org.apache.ibatis.annotations.Mapper;

/**
 * RAG 评测运行记录 Mapper
 * 对应数据表: rag_eval_run
 */
@Mapper
public interface RagEvalRunMapper extends BaseMapper<RagEvalRun> {
}
