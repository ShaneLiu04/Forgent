package com.simon.agentcraft.service.code;

import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.model.CodeArtifact;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * CodeGeneratorService：代码生成服务
 *
 * <p>基于 LLM 根据需求描述生成高质量代码，支持代码生成、重构和测试用例生成。
 * 当模型不可用时自动降级为模板化结果并记录原因，保证接口可用性。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CodeGeneratorService {

    private final AiConfigHolder aiConfigHolder;

    private static final int MAX_CODE_LENGTH = 32_768;
    private static final Pattern CODE_BLOCK_PATTERN = Pattern.compile(
            "```(?:\\w+)?\\s*\\n?([\\s\\S]*?)\\n?```");

    /**
     * 根据需求描述生成代码
     *
     * @param description 需求描述
     * @param language    编程语言
     * @param context     上下文信息（已有代码、约束等）
     * @return 代码生成结果
     */
    public CodeArtifact generate(String description, String language, String context) {
        log.info("[CodeGenerator] 生成代码: language={} description='{}'", language, description);

        CodeArtifact artifact = new CodeArtifact();
        artifact.setLanguage(language);

        String prompt = buildGeneratePrompt(description, language, context);
        String response = callModelSafe(prompt);

        if (StringUtils.hasText(response)) {
            artifact.setCode(extractCodeBlock(response));
            artifact.setExplanation(extractExplanation(response));
            artifact.setDependencies(extractDependencies(response));
            artifact.setFileName(guessFileName(description, language));
            artifact.setLineCount(estimateLineCount(artifact.getCode()));
            artifact.setComplexityScore(estimateComplexity(description, artifact.getCode()));
        } else {
            artifact.setCode("// 代码生成服务暂时不可用，请稍后重试\\n" + description);
            artifact.setExplanation("AI 模型调用失败或未配置，已返回占位代码。");
            artifact.setDependencies(Collections.emptyList());
        }

        return artifact;
    }

    /**
     * 重构现有代码
     *
     * @param code     原始代码
     * @param language 编程语言
     * @param goal     重构目标
     * @return 重构后的代码结果
     */
    public CodeArtifact refactor(String code, String language, String goal) {
        log.info("[CodeGenerator] 重构代码: language={} goal='{}'", language, goal);

        CodeArtifact artifact = new CodeArtifact();
        artifact.setLanguage(language);

        String prompt = buildRefactorPrompt(code, language, goal);
        String response = callModelSafe(prompt);

        if (StringUtils.hasText(response)) {
            artifact.setCode(extractCodeBlock(response));
            artifact.setExplanation(extractExplanation(response));
            artifact.setDependencies(extractDependencies(response));
            artifact.setFileName(guessFileName(goal, language));
            artifact.setLineCount(estimateLineCount(artifact.getCode()));
            artifact.setComplexityScore(estimateComplexity(goal, artifact.getCode()));
        } else {
            artifact.setCode(code);
            artifact.setExplanation("AI 模型调用失败，已返回原始代码。重构目标: " + goal);
            artifact.setDependencies(Collections.emptyList());
        }

        return artifact;
    }

    /**
     * 生成测试用例
     *
     * @param code         被测代码
     * @param language     编程语言
     * @param testFramework 测试框架
     * @return 测试用例代码列表
     */
    public List<String> generateTests(String code, String language, String testFramework) {
        log.info("[CodeGenerator] 生成测试: language={} framework={}", language, testFramework);

        String prompt = buildTestPrompt(code, language, testFramework);
        String response = callModelSafe(prompt);

        if (!StringUtils.hasText(response)) {
            return List.of("// " + testFramework + " 测试用例生成失败，请检查 AI 配置");
        }

        return splitTests(extractCodeBlock(response));
    }

    // ===================== 私有工具方法 =====================

    private String callModelSafe(String prompt) {
        try {
            ChatModel model = aiConfigHolder.getChatModel();
            if (model == null) {
                log.warn("[CodeGenerator] 当前未配置可用的 ChatModel");
                return "";
            }
            String response = model.call(prompt);
            return StringUtils.hasText(response) ? response.trim() : "";
        } catch (Exception e) {
            log.warn("[CodeGenerator] 模型调用失败: {}", e.getMessage());
            return "";
        }
    }

    private String buildGeneratePrompt(String description, String language, String context) {
        return String.format(
                "你是一名资深 %s 开发工程师。请根据以下需求生成高质量、可运行的代码。\\n\\n" +
                "需求描述：\\n%s\\n\\n" +
                "上下文/约束：\\n%s\\n\\n" +
                "输出要求：\\n" +
                "1. 仅返回一个 markdown 代码块（```%s ... ```）；\\n" +
                "2. 代码后简要说明实现思路（中文，不超过 200 字）；\\n" +
                "3. 如有外部依赖，请在代码块前或后单独列出，格式为：Dependencies: dependency1, dependency2。",
                language, description, StringUtils.hasText(context) ? context : "无", language);
    }

    private String buildRefactorPrompt(String code, String language, String goal) {
        return String.format(
                "你是一名资深 %s 开发工程师。请对以下代码进行重构，目标：%s。\\n\\n" +
                "原始代码：\\n```%s\\n%s\\n```\\n\\n" +
                "输出要求：\\n" +
                "1. 仅返回重构后的 markdown 代码块；\\n" +
                "2. 简要说明主要改动点（中文，不超过 200 字）；\\n" +
                "3. 如有新增依赖，请单独列出 Dependencies: ...",
                language, goal, language, code);
    }

    private String buildTestPrompt(String code, String language, String testFramework) {
        return String.format(
                "你是一名资深测试工程师。请为以下 %s 代码生成 %s 测试用例。\\n\\n" +
                "被测代码：\\n```%s\\n%s\\n```\\n\\n" +
                "输出要求：\\n" +
                "1. 仅返回 markdown 代码块，包含完整可运行的测试类/函数；\\n" +
                "2. 覆盖正常路径与边界情况；\\n" +
                "3. 简要说明测试设计思路（中文，不超过 150 字）。",
                language, testFramework, language, code);
    }

    private String extractCodeBlock(String response) {
        Matcher matcher = CODE_BLOCK_PATTERN.matcher(response);
        if (matcher.find()) {
            String code = matcher.group(1).trim();
            return code.length() > MAX_CODE_LENGTH ? code.substring(0, MAX_CODE_LENGTH) : code;
        }
        // 未命中代码块时，将整段返回作为代码
        String trimmed = response.trim();
        return trimmed.length() > MAX_CODE_LENGTH ? trimmed.substring(0, MAX_CODE_LENGTH) : trimmed;
    }

    private String extractExplanation(String response) {
        // 取代码块之后的内容作为说明
        int lastBlockEnd = response.lastIndexOf("```");
        if (lastBlockEnd > 0 && lastBlockEnd + 3 < response.length()) {
            String tail = response.substring(lastBlockEnd + 3).trim();
            if (StringUtils.hasText(tail)) {
                return tail;
            }
        }
        return "由 AI 模型生成，请结合业务场景 review。";
    }

    private List<String> extractDependencies(String response) {
        Pattern depPattern = Pattern.compile("(?:Dependencies|依赖)[:：]\\s*(.+)", Pattern.CASE_INSENSITIVE);
        Matcher matcher = depPattern.matcher(response);
        if (matcher.find()) {
            return Arrays.stream(matcher.group(1).split("[,，]"))
                    .map(String::trim)
                    .filter(StringUtils::hasText)
                    .toList();
        }
        return Collections.emptyList();
    }

    private String guessFileName(String description, String language) {
        String ext = switch (language.toLowerCase()) {
            case "java" -> ".java";
            case "python", "py" -> ".py";
            case "javascript", "js" -> ".js";
            case "typescript", "ts" -> ".ts";
            case "go", "golang" -> ".go";
            case "rust" -> ".rs";
            case "c++", "cpp" -> ".cpp";
            case "c#", "csharp", "cs" -> ".cs";
            default -> ".txt";
        };
        String base = description.replaceAll("[^\\w\\u4e00-\\u9fa5]+", "_").substring(0, Math.min(20, description.length()));
        return base + ext;
    }

    private int estimateLineCount(String code) {
        if (!StringUtils.hasText(code)) return 0;
        return (int) Arrays.stream(code.split("\\r?\\n")).filter(line -> !line.trim().isEmpty()).count();
    }

    private int estimateComplexity(String description, String code) {
        // 简单启发式：代码长度与需求关键词
        int score = 3;
        if (description.contains("并发") || description.contains("多线程") || description.contains("分布式")) score += 3;
        if (code.length() > 2000) score += 2;
        if (code.length() > 500) score += 1;
        return Math.min(10, Math.max(1, score));
    }

    private List<String> splitTests(String code) {
        if (!StringUtils.hasText(code)) {
            return Collections.emptyList();
        }
        // 按类/函数级别拆分测试文件：简单按两个换行分割
        return Arrays.stream(code.split("\\n\\n"))
                .map(String::trim)
                .filter(StringUtils::hasText)
                .toList();
    }
}
