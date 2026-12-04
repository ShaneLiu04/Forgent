package com.simon.agentcraft.service;

import com.simon.agentcraft.entity.RagEvalDataset;
import com.simon.agentcraft.entity.dto.RagEvalDatasetCreateDTO;
import com.simon.agentcraft.entity.dto.RagEvalQuestionBatchDTO;
import com.simon.agentcraft.entity.dto.RagEvalRunRequestDTO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.entity.vo.RagEvalResultVO;
import com.simon.agentcraft.entity.vo.RagEvalRunVO;

import java.util.List;
import java.util.Map;

/**
 * RAG 评测平台服务接口
 */
public interface RagEvaluationService {

    /**
     * 创建评测数据集
     * @return 数据集 ID
     */
    Long createDataset(RagEvalDatasetCreateDTO dto);

    /**
     * 列出所有数据集
     */
    List<RagEvalDataset> listDatasets();

    /**
     * 获取数据集详情（含问题列表）
     * @return dataset + questions 的映射
     */
    Map<String, Object> getDatasetDetail(Long datasetId);

    /**
     * 批量添加评测问题
     */
    void addQuestions(Long datasetId, RagEvalQuestionBatchDTO dto);

    /**
     * 列出所有评测运行记录（按创建时间降序）
     */
    List<RagEvalRunVO> listRuns();

    /**
     * 启动异步评测运行
     * @return 运行 UUID
     */
    String runEvaluation(RagEvalRunRequestDTO dto);

    /**
     * 获取运行记录详情
     */
    RagEvalRunVO getRun(String runId);

    /**
     * 分页获取运行结果明细
     */
    PageVO<RagEvalResultVO> getRunResults(String runId, int page, int size);

    /**
     * 导出运行结果
     * @param format csv 或 json
     * @return 文件字节数组
     */
    byte[] exportRunResults(String runId, String format);
}
