package com.simon.agentcraft.common;

/**
 * RAG 与 Agent 流程中复用的文本/标识常量。
 *
 * <p>集中兜底话术、紧急提示等文案，避免散落在 Prompt 模板、安全护栏、统计组件中导致不一致。</p>
 */
public final class RagConstants {

    private RagConstants() {
        // 工具类禁止实例化
    }

    /** 兜底回答统一提示语（用户可见核心短句） */
    public static final String FALLBACK_NOTICE = "当前知识库中未找到与您问题高度相关的参考内容";

    /** 兜底回答完整用户提示 */
    public static final String FALLBACK_NOTICE_FULL = "\n\n---\n" +
            "ℹ️ **说明**：" + FALLBACK_NOTICE + "，" +
            "以上回答基于通用知识，仅供参考。\n" +
            "**建议结合更准确的资料或咨询相关专业人员**。";

    /** 紧急情况统一提示 */
    public static final String EMERGENCY_NOTICE = "\n\n---\n" +
            "⚠️ **紧急提示**：当前问题可能涉及高风险或紧急情形。\n" +
            "**请立即联系相关专业机构、现场负责人或当地紧急服务渠道**。\n" +
            "不要仅依赖自动回答进行处置。";
}
