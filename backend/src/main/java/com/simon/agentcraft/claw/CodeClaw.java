package com.simon.agentcraft.claw;

import com.simon.agentcraft.model.CodeArtifact;
import com.simon.agentcraft.service.code.CodeGeneratorService;
import com.simon.agentcraft.service.code.CodeReviewService;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import java.util.*;

/**
 * CodeClaw：代码工具爪，封装代码生成、审查、优化能力
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CodeClaw implements Claw<CodeClaw.CodeInput, CodeClaw.CodeResult> {

    private final CodeGeneratorService codeGenerator;
    private final CodeReviewService codeReview;

    @Override public String getClawId() { return "code_tool"; }
    @Override public String getClawName() { return "代码工具"; }
    @Override public String getClawDescription() { return "代码生成、审查、重构、解释和测试。支持多种编程语言。"; }
    @Override public ClawType getClawType() { return ClawType.BUILT_IN; }
    @Override public String getCapability() { return "code_generation_review"; }

    @Override
    public CodeResult execute(CodeInput input) {
        log.info("[CodeClaw] 执行操作: action={} language={}", input.getAction(), input.getLanguage());
        CodeResult result = new CodeResult();
        result.setAction(input.getAction().name());
        result.setLanguage(input.getLanguage());

        try {
            switch (input.getAction()) {
                case GENERATE -> {
                    CodeArtifact artifact = codeGenerator.generate(input.getDescription(), input.getLanguage(), input.getContext());
                    result.setCode(artifact.getCode());
                    result.setExplanation(artifact.getExplanation());
                    result.setDependencies(artifact.getDependencies());
                }
                case REVIEW -> {
                    List<String> issues = codeReview.review(input.getCode(), input.getLanguage());
                    result.setIssues(issues);
                    result.setCode(input.getCode());
                }
                case REFACTOR -> {
                    CodeArtifact refactored = codeGenerator.refactor(input.getCode(), input.getLanguage(), input.getRefactorGoal());
                    result.setCode(refactored.getCode());
                    result.setExplanation(refactored.getExplanation());
                }
                case EXPLAIN -> {
                    String explanation = codeReview.explain(input.getCode(), input.getLanguage());
                    result.setExplanation(explanation);
                    result.setCode(input.getCode());
                }
                case TEST -> {
                    List<String> testCases = codeGenerator.generateTests(input.getCode(), input.getLanguage(), input.getTestFramework());
                    result.setTestCases(testCases);
                    result.setCode(input.getCode());
                }
            }
            result.setSuccess(true);
        } catch (Exception e) {
            log.error("[CodeClaw] 执行失败: action={}", input.getAction(), e);
            result.setSuccess(false); result.setError(e.getMessage());
        }
        return result;
    }

    @Override public Map<String, Object> getParameterSchema() {
        return Map.of("action", Map.of("type", "string", "description", "GENERATE/REVIEW/REFACTOR/EXPLAIN/TEST"), "code", Map.of("type", "string", "description", "代码内容"), "language", Map.of("type", "string", "description", "编程语言"));
    }

    @Data public static class CodeInput {
        public enum Action { GENERATE, REVIEW, REFACTOR, EXPLAIN, TEST }
        private Action action;
        private String code;
        private String description;
        private String language = "java";
        private String context;
        private String refactorGoal;
        private String testFramework = "junit";
    }
    @Data public static class CodeResult {
        private boolean success;
        private String action;
        private String language;
        private String code;
        private String explanation;
        private List<String> issues;
        private List<String> dependencies;
        private List<String> testCases;
        private String error;
    }
}
