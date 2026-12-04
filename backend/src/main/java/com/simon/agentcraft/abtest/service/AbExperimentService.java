package com.simon.agentcraft.abtest.service;

import com.simon.agentcraft.abtest.dto.AbExperimentDTO;
import com.simon.agentcraft.abtest.vo.AbExperimentMetricsVO;
import com.simon.agentcraft.abtest.vo.AbExperimentVO;

import java.util.List;

/**
 * A/B 实验管理服务接口
 */
public interface AbExperimentService {

    /**
     * 创建实验（含 variants）
     */
    Long createExperiment(AbExperimentDTO dto, Long operatorId);

    /**
     * 更新实验（含 variants）
     */
    void updateExperiment(Long id, AbExperimentDTO dto);

    /**
     * 删除实验（逻辑删除）
     */
    void deleteExperiment(Long id);

    /**
     * 获取实验详情
     */
    AbExperimentVO getExperiment(Long id);

    /**
     * 列出所有实验（按创建时间降序）
     */
    List<AbExperimentVO> listExperiments();

    /**
     * 启动实验
     */
    void startExperiment(Long id);

    /**
     * 暂停实验
     */
    void pauseExperiment(Long id);

    /**
     * 完成实验
     */
    void completeExperiment(Long id);

    /**
     * 获取实验聚合指标
     */
    AbExperimentMetricsVO getMetrics(Long experimentId);
}
