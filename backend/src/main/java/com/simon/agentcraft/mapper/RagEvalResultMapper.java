package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.RagEvalResult;
import org.apache.ibatis.annotations.Mapper;

/**
 * RAG 评测结果明细 Mapper
 * 对应数据表: rag_eval_result
 */
@Mapper
public interface RagEvalResultMapper extends BaseMapper<RagEvalResult> {
}
