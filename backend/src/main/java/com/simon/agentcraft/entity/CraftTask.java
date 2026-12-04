package com.simon.agentcraft.entity;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * CraftTask：任务计划 DAG
 *
 * <p>由 AutoPlanner 生成，包含步骤列表和依赖关系。</p>
 */
@Data
public class CraftTask {

    /** 目标 */
    private String goal;

    /** 任务类型 */
    private TaskType taskType;

    /** 步骤列表 */
    private List<Step> steps = new ArrayList<>();

    /** 预估预算 */
    private Map<String, Object> estimatedBudget;

    /** 实际消耗 */
    private Map<String, Object> actualBudget;

    /** 计划状态 */
    private Status status = Status.PLANNED;

    /** 中止原因 */
    private String abortReason;

    /** 当前执行的步骤索引 */
    private transient int currentStepIndex = 0;

    public Step getCurrentStep() {
        if (steps == null || steps.isEmpty() || currentStepIndex >= steps.size()) {
            return null;
        }
        return steps.get(currentStepIndex);
    }

    public void advance() {
        currentStepIndex++;
    }

    // ==================== 枚举 ====================

    public enum TaskType {
        RESEARCH_REPORT, COMPARATIVE_ANALYSIS, CODE_GENERATION,
        DATA_ANALYSIS, DOCUMENT_CREATION, TECH_BLOG_CRAWL, GENERIC
    }

    public enum Status {
        PLANNED, RUNNING, PAUSED, COMPLETED, FAILED, ABORTED
    }

    // ==================== Step 内部类 ====================

    @Data
    public static class Step {
        private String id;
        private String name;
        private String description;
        private int order;
        private Status status = Status.PENDING;
        private Priority priority = Priority.MEDIUM;
        private List<String> tools = new ArrayList<>();
        private List<String> dependencies = new ArrayList<>();
        private int tokenBudget;
        private int timeBudget;
        private boolean checkpoint = false;
        private String output;
        private String error;

        public enum Status {
            PENDING, RUNNING, COMPLETED, FAILED, SKIPPED
        }

        public enum Priority {
            HIGH, MEDIUM, LOW
        }
    }
}
