package com.simon.agentcraft.service;

import java.util.List;
import java.util.Map;

/**
 * 数据统计服务接口
 */
public interface StatsService {

    /**
     * 首页统计数据（大屏）
     * @param timeRange  时间范围：today / week / month
     */
    Map<String, Object> getDashboard(String timeRange);

    /**
     * 近 N 天问答趋势
     * @param days 天数（1-90）
     */
    List<Map<String, Object>> getTrend(int days);

    /**
     * Tool 调用分布
     */
    List<Map<String, Object>> getToolDistribution();

    /**
     * 热门知识库排行（Top 10）
     */
    List<Map<String, Object>> getHotKb();

    /**
     * 平均响应时间统计
     */
    Map<String, Object> getResponseTimeStats();
}
