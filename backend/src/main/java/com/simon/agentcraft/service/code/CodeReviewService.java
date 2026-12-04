package com.simon.agentcraft.service.code;

import com.simon.agentcraft.config.AiConfigHolder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * CodeReviewService：代码审查服务
 *
 * <p>基于 LLM 对代码进行静态审查，返回问题列表、改进建议与代码解释。
 * 模型不可用时返回降级提示，避免接口直接失败。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CodeReviewService {

    private final AiConfigHolder aiConfigHolder;

    private static final int MAX_REVIEW_ISSUES = 10;
    private static final Pattern NUMBERED_ITEM_PATTERN = Pattern.compile(
            "^\\s*(?:\\d+[.、]|[-*])\\s*(.+)$", Pattern.MULTILINE);

    /**
     * 审查代码，返回问题列表
     *
     * @param code     被审查代码
     * @param language 编程语言
     * @return 问题与改进建议列表
     */
    public List<String> review(String code, String language) {
        log.info("[CodeReview] 审查代码: language={} length={}", language, code != null ? code.length() : 0);

        if (!StringUtils.hasText(code)) {
            return List.of("代码内容为空，无需审查");
        }

        String prompt = buildReviewPrompt(code, language);
        String response = callModelSafe(prompt);

        if (StringUtils.hasText(response)) {
            List<String> issues = extractItems(response);
            return issues.isEmpty() ? List.of("未发现明显问题，建议结合实际业务场景进一步 review") : issues;
        }

        return List.of("代码审查服务暂时不可用，请检查 AI 模型配置");
    }

    /**
     * 解释代码功能
     *
     * @param code     被解释代码
     * @param language 编程语言
     * @return 代码功能说明
     */
    public String explain(String code, String language) {
        log.info("[CodeReview] 解释代码: language={}", language);

        if (!StringUtils.hasText(code)) {
            return "代码内容为空，无法解释";
        }

        String prompt = buildExplainPrompt(code, language);
        String response = callModelSafe(prompt);

        return StringUtils.hasText(response) ? response.trim()
                : "代码解释服务暂时不可用，请检查 AI 模型配置";
    }

    // ===================== 私有工具方法 =====================

    private String callModelSafe(String prompt) {
        try {
            ChatModel model = aiConfigHolder.getChatModel();
            if (model == null) {
                log.warn("[CodeReview] 当前未配置可用的 ChatModel");
                return "";
            }
            String response = model.call(prompt);
            return StringUtils.hasText(response) ? response.trim() : "";
        } catch (Exception e) {
            log.warn("[CodeReview] 模型调用失败: {}", e.getMessage());
            return "";
        }
    }

    private String buildReviewPrompt(String code, String language) {
        return String.format(
                "你是一名资深 %s 代码审查专家。请对以下代码进行审查，关注：\n" +
                "1. 潜在 Bug 与空指针/越界风险；\n" +
                "2. 性能问题与不必要的复杂度；\n" +
                "3. 可读性与命名规范；\n" +
                "4. 安全漏洞（如注入、硬编码敏感信息）；\n" +
                "5. 可维护性与 SOLID 原则。\n\n" +
                "被审代码：\n```%s\n%s\n```\n\n" +
                "输出要求：\n" +
                "1. 以编号列表形式返回最多 %d 条问题或建议；\n" +
                "2. 每条包含问题描述、影响与具体改进建议；\n" +
                "3. 如无严重问题，请返回 '未发现明显问题'。",
                language, language, code, MAX_REVIEW_ISSUES);
    }

    private String buildExplainPrompt(String code, String language) {
        return String.format(
                "你是一名资深 %s 开发工程师。请用通俗易懂的中文解释以下代码的功能、主要逻辑和关键设计决策。\n\n" +
                "代码：\n```%s\n%s\n```\n\n" +
                "输出要求：\n" +
                "1. 先一句话总结功能；\n" +
                "2. 分点说明主要逻辑；\n" +
                "3. 指出值得注意的实现细节。",
                language, language, code);
    }

    private List<String> extractItems(String response) {
        String cleaned = response.replaceAll("```[\\s\\S]*?```", "").trim();
        if (cleaned.contains("未发现明显问题") || cleaned.contains("暂无问题")) {
            return List.of("未发现明显问题");
        }

        return NUMBERED_ITEM_PATTERN.matcher(cleaned)
                .results()
                .map(mr -> mr.group(1).trim())
                .filter(StringUtils::hasText)
                .limit(MAX_REVIEW_ISSUES)
                .collect(Collectors.toList());
    }
}
