package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.RagEvalQuestion;
import org.apache.ibatis.annotations.Mapper;

/**
 * RAG 评测问题 Mapper
 * 对应数据表: rag_eval_question
 */
@Mapper
public interface RagEvalQuestionMapper extends BaseMapper<RagEvalQuestion> {
}
