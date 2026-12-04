package com.simon.agentcraft.model;

import com.simon.agentcraft.entity.CraftTask;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 任务复杂度分析器
 *
 * <p>基于决策树 + 打分机制对任务描述进行多维度分析，输出对应的模型层级建议。</p>
 *
 * <p>分析维度：</p>
 * <ul>
 *   <li>任务长度：短（&lt;80）/ 中（80-300）/ 长（&gt;300）</li>
 *   <li>关键词匹配：复杂动词（分析、设计、规划等）加分；简单动词（查询、搜索等）减分</li>
 *   <li>工具数量需求：描述中提及多工具或需要多步骤 → 复杂</li>
 *   <li>历史任务成功率：同类任务成功率低 → 需要更强模型（预留扩展接口）</li>
 * </ul>
 */
@Slf4j
@Component
public class TaskComplexityAnalyzer {

    // 复杂任务关键词（遇到则加分）
    private static final List<String> COMPLEX_KEYWORDS = Arrays.asList(
            "规划", "设计", "分析", "研究", "对比", "评估", "生成", "制作", "编写",
            "调研", "策划", "优化", "诊断", "预测", "总结", "报告", "PPT", "文档",
            "代码", "重构", "架构", "算法", "模型", "训练", "调优", "部署",
            "多步骤", "多轮", "复杂", "深度", "综合", "全面", "详细",
            "plan", "design", "analyze", "research", "compare", "evaluate",
            "generate", "create", "build", "develop", "optimize", "implement",
            "architecture", "algorithm", "model", "train", "tune", "deploy"
    );

    // 简单任务关键词（遇到则减分）
    private static final List<String> SIMPLE_KEYWORDS = Arrays.asList(
            "查询", "搜索", "查找", "是什么", "如何", "为什么", "怎么", "哪里",
            "谁", "多少", "几个", "推荐", "简单", "快速", "一下",
            "search", "query", "find", "what", "how", "why", "where", "who"
    );

    // 多工具暗示词（暗示需要多工具协作）
    private static final List<String> MULTI_TOOL_HINTS = Arrays.asList(
            "抓取", "爬取", "翻译", "摘要", "标签", "索引", "导出",
            "浏览", "点击", "填写", "截图", "上传", "下载",
            "crawl", "scrape", "translate", "summarize", "tag", "index", "export",
            "browse", "click", "fill", "screenshot", "upload", "download"
    );

    // 正则：匹配数字+工具单位（如 "3 个工具"）
    private static final Pattern TOOL_COUNT_PATTERN = Pattern.compile("(\\d+)\\s*[个种件套]?\\s*(?:工具|步骤|环节|agent|tool|step)");

    /**
     * 分析任务复杂度并返回建议的模型层级
     *
     * @param taskDescription 任务描述
     * @return 建议的模型层级
     */
    public ModelTier analyze(String taskDescription) {
        if (taskDescription == null || taskDescription.isBlank()) {
            return ModelTier.TIER_1;
        }

        String desc = taskDescription.trim().toLowerCase();
        int score = 0;

        // 维度 1：任务长度
        score += analyzeLength(desc);

        // 维度 2：关键词匹配
        score += analyzeKeywords(desc);

        // 维度 3：工具数量需求
        score += analyzeToolRequirement(desc);

        // 维度 4：历史任务成功率（预留扩展，默认中性）
        score += analyzeHistoricalSuccess(desc);

        log.info("[TaskComplexityAnalyzer] 任务复杂度评分: desc='{}' score={}",
                desc.substring(0, Math.min(60, desc.length())), score);

        // 决策树：根据总分映射到 ModelTier
        return mapScoreToTier(score);
    }

    /**
     * 根据任务类型直接推断复杂度（辅助方法）
     */
    public ModelTier analyzeByTaskType(CraftTask.TaskType taskType) {
        if (taskType == null) {
            return ModelTier.TIER_2;
        }
        return switch (taskType) {
            case RESEARCH_REPORT, COMPARATIVE_ANALYSIS, CODE_GENERATION -> ModelTier.TIER_3;
            case DATA_ANALYSIS, DOCUMENT_CREATION, TECH_BLOG_CRAWL -> ModelTier.TIER_2;
            case GENERIC -> ModelTier.TIER_2;
        };
    }

    // ==================== 私有分析方法 ====================

    /**
     * 分析任务长度
     */
    private int analyzeLength(String desc) {
        int len = desc.length();
        if (len < 80) {
            return -1; // 短任务 → 简单
        } else if (len < 300) {
            return 0;  // 中等长度 → 中性
        } else {
            return 2;  // 长任务 → 复杂
        }
    }

    /**
     * 分析关键词匹配
     */
    private int analyzeKeywords(String desc) {
        int score = 0;
        for (String kw : COMPLEX_KEYWORDS) {
            if (desc.contains(kw.toLowerCase())) {
                score += 2;
            }
        }
        for (String kw : SIMPLE_KEYWORDS) {
            if (desc.contains(kw.toLowerCase())) {
                score -= 1;
            }
        }
        return score;
    }

    /**
     * 分析工具数量需求
     */
    private int analyzeToolRequirement(String desc) {
        int score = 0;

        // 显式工具数量匹配
        Matcher matcher = TOOL_COUNT_PATTERN.matcher(desc);
        while (matcher.find()) {
            int count = Integer.parseInt(matcher.group(1));
            if (count >= 3) {
                score += 3;
            } else if (count >= 2) {
                score += 1;
            }
        }

        // 多工具暗示词
        int hintCount = 0;
        for (String hint : MULTI_TOOL_HINTS) {
            if (desc.contains(hint.toLowerCase())) {
                hintCount++;
            }
        }
        if (hintCount >= 3) {
            score += 3;
        } else if (hintCount >= 1) {
            score += 1;
        }

        return score;
    }

    /**
     * 分析历史任务成功率（预留扩展接口）
     *
     * <p>当前实现返回中性分数，未来可接入记忆层或数据库统计同类任务成功率。</p>
     */
    private int analyzeHistoricalSuccess(String desc) {
        // TODO: 接入 MemoryRecallService 查询同类任务历史成功率
        // 若成功率 < 0.5，返回 +2（需要更强模型）
        // 若成功率 > 0.8，返回 -1（轻量模型即可）
        return 0;
    }

    /**
     * 将综合分数映射到 ModelTier
     */
    private ModelTier mapScoreToTier(int score) {
        if (score <= 0) {
            return ModelTier.TIER_1; // 简单任务
        } else if (score <= 5) {
            return ModelTier.TIER_2; // 标准任务
        } else {
            return ModelTier.TIER_3; // 复杂任务
        }
    }
}
