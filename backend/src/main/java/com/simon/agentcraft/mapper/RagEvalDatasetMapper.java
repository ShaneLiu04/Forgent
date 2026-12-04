package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.RagEvalDataset;
import org.apache.ibatis.annotations.Mapper;

/**
 * RAG 评测数据集 Mapper
 * 对应数据表: rag_eval_dataset
 */
@Mapper
public interface RagEvalDatasetMapper extends BaseMapper<RagEvalDataset> {
}
