package com.simon.agentcraft.controller;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.alibaba.fastjson2.JSONObject;
import com.simon.agentcraft.abtest.service.AbExperimentEventService;
import com.simon.agentcraft.agent.CraftEngine;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.support.KbIdsParser;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import org.springframework.security.concurrent.DelegatingSecurityContextExecutorService;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * AgentCraft-Claw 智能对话控制器
 * 支持流式问答、会话管理、历史记录、反馈与导出等核心功能
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/chat")
@RequiredArgsConstructor
@Tag(name = "Chat 流式对话", description = "智能问答流式对话、会话管理与导出")
@SecurityRequirement(name = "bearerAuth")
public class CraftChatController {

    private final CraftEngine agentCraftAgent;
    private final UserService userService;
    private final QaConversationMapper qaConversationMapper;
    private final QaMessageMapper qaMessageMapper;
    private final AbExperimentEventService abExperimentEventService;

    // 用 DelegatingSecurityContextExecutorService 包装，确保 SecurityContext 传递到异步线程
    // 使用有界线程池，避免高并发下无限创建线程导致 OOM
    private final ExecutorService executor =
            new DelegatingSecurityContextExecutorService(new ThreadPoolExecutor(
                    2, Math.min(Runtime.getRuntime().availableProcessors() * 2, 16),
                    60L, TimeUnit.SECONDS,
                    new LinkedBlockingQueue<>(512),
                    new ThreadPoolExecutor.CallerRunsPolicy()));

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    // ==================== SSE 流式问答 ====================

    /**
     * SSE 流式问答
     * GET /api/v2/chat/stream?conversationId=xxx&message=xxx&kbIds=1,2,3
     */
    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "SSE 流式问答", description = "基于 SSE 的流式智能问答接口")
    public SseEmitter stream(
            @Parameter(description = "会话ID") @RequestParam(required = false) Long conversationId,
            @Parameter(description = "用户消息", required = true) @RequestParam String message,
            @Parameter(description = "知识库ID列表，逗号分隔") @RequestParam(required = false) String kbIds) {

        if (message == null || message.isBlank() || message.length() > 8000) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "消息长度必须在 1-8000 字符之间");
        }
        final List<Long> parsedKbIds;
        try {
            parsedKbIds = KbIdsParser.parse(kbIds);
        } catch (IllegalArgumentException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), e.getMessage());
        }
        if (parsedKbIds.size() > 50) {
            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "kbIds 最多 50 个");
        }

        SseEmitter emitter = new SseEmitter(120_000L);
        Long userId = userService.getCurrentUserId();
        String userIdStr = String.valueOf(userId);

        executor.execute(() -> {
            try {
                agentCraftAgent.execute(userIdStr, conversationId, message, parsedKbIds, emitter);
            } catch (Exception e) {
                log.error("[CraftChatController] stream异常", e);
                emitter.completeWithError(e);
            }
        });

        return emitter;
    }

    // ==================== 会话管理 ====================

    /**
     * 分页获取当前用户的会话列表
     * GET /api/v2/chat/conversations?current=1&size=20
     */
    @GetMapping("/conversations")
    @Operation(summary = "分页获取会话列表", description = "获取当前用户的对话会话列表")
    public Result<PageVO<QaConversation>> listConversations(
            @Parameter(description = "当前页") @RequestParam(value = "current", defaultValue = "1") Integer current,
            @Parameter(description = "每页大小") @RequestParam(value = "size", defaultValue = "20") Integer size) {

        Long userId = userService.getCurrentUserId();
        Page<QaConversation> page = new Page<>(Math.max(current, 1), Math.min(Math.max(size, 1), 100));
        qaConversationMapper.selectPage(page, new LambdaQueryWrapper<QaConversation>()
                .eq(QaConversation::getUserId, userId)
                .eq(QaConversation::getDeleted, 0)
                .orderByDesc(QaConversation::getLastActive));

        return Result.success(PageVO.of(page));
    }

    /**
     * 获取会话消息历史
     * GET /api/v2/chat/history/{conversationId}?current=1&size=50
     */
    @GetMapping("/history/{conversationId}")
    @Operation(summary = "获取会话消息历史", description = "分页查询指定会话的消息记录")
    public Result<PageVO<QaMessage>> getHistory(
            @Parameter(description = "会话ID") @PathVariable Long conversationId,
            @Parameter(description = "当前页") @RequestParam(value = "current", defaultValue = "1") Integer current,
            @Parameter(description = "每页大小") @RequestParam(value = "size", defaultValue = "50") Integer size) {

        Long userId = userService.getCurrentUserId();
        QaConversation conv = qaConversationMapper.selectById(conversationId);
        if (conv == null || !conv.getUserId().equals(userId)) {
            return Result.error("会话不存在或无权访问");
        }

        Page<QaMessage> page = new Page<>(Math.max(current, 1), Math.min(Math.max(size, 1), 200));
        qaMessageMapper.selectPage(page, new LambdaQueryWrapper<QaMessage>()
                .eq(QaMessage::getConversationId, conversationId)
                .orderByAsc(QaMessage::getCreateTime));

        return Result.success(PageVO.of(page));
    }

    /**
     * 删除会话
     * DELETE /api/v2/chat/conversations/{conversationId}
     */
    @DeleteMapping("/conversations/{conversationId}")
    @Operation(summary = "删除会话", description = "软删除指定会话及其消息")
    public Result<Void> deleteConversation(@Parameter(description = "会话ID") @PathVariable Long conversationId) {
        Long userId = userService.getCurrentUserId();
        QaConversation conv = qaConversationMapper.selectById(conversationId);
        if (conv == null || !conv.getUserId().equals(userId)) {
            return Result.error("会话不存在或无权访问");
        }
        qaConversationMapper.deleteById(conversationId);
        return Result.success();
    }

    // ==================== 消息反馈 ====================

    /**
     * 提交消息反馈
     * POST /api/v2/chat/feedback  body: {messageId, rating}
     */
    @PostMapping("/feedback")
    @Operation(summary = "提交消息反馈", description = "对单条消息进行有用/无用反馈")
    public Result<Void> submitFeedback(@Valid @RequestBody FeedbackDTO dto) {
        QaMessage message = qaMessageMapper.selectById(dto.getMessageId());
        if (message == null) {
            return Result.error("消息不存在");
        }
        // 验证消息归属（通过会话）
        Long userId = userService.getCurrentUserId();
        QaConversation conv = qaConversationMapper.selectById(message.getConversationId());
        if (conv == null || !conv.getUserId().equals(userId)) {
            return Result.error("无权操作此消息");
        }
        message.setFeedback(dto.getRating());
        qaMessageMapper.updateById(message);

        // A/B 实验反馈埋点：对消息命中的每个实验 variant 写入 feedback 事件
        recordAbExperimentFeedback(message, userId);

        return Result.success();
    }

    private void recordAbExperimentFeedback(QaMessage message, Long userId) {
        if (message.getAbExperiments() == null || message.getAbExperiments().isBlank()) {
            return;
        }
        try {
            JSONArray arr = JSON.parseArray(message.getAbExperiments());
            String sessionId = String.valueOf(message.getConversationId());
            for (int i = 0; i < arr.size(); i++) {
                JSONObject obj = arr.getJSONObject(i);
                Long experimentId = obj.getLong("experimentId");
                Long variantId = obj.getLong("variantId");
                if (experimentId == null || variantId == null) {
                    continue;
                }
                abExperimentEventService.recordFeedback(experimentId, variantId, userId, sessionId, message.getFeedback());
            }
        } catch (Exception e) {
            log.warn("[CraftChatController] A/B 实验反馈埋点失败: {}", e.getMessage());
        }
    }

    // ==================== 导出 ====================

    /**
     * 导出会话为 Markdown 文件
     * GET /api/v2/chat/export/{conversationId}
     */
    @GetMapping("/export/{conversationId}")
    @Operation(summary = "导出会话为 Markdown", description = "将会话内容导出为 Markdown 文件下载")
    public ResponseEntity<byte[]> exportMarkdown(@Parameter(description = "会话ID") @PathVariable Long conversationId) {
        Long userId = userService.getCurrentUserId();
        QaConversation conv = qaConversationMapper.selectById(conversationId);
        if (conv == null || !conv.getUserId().equals(userId)) {
            return ResponseEntity.notFound().build();
        }

        List<QaMessage> messages = qaMessageMapper.selectList(
                new LambdaQueryWrapper<QaMessage>()
                        .eq(QaMessage::getConversationId, conversationId)
                        .orderByAsc(QaMessage::getCreateTime));

        String markdown = buildMarkdown(conv, messages);
        byte[] bytes = markdown.getBytes(StandardCharsets.UTF_8);

        String filename = "agentcraft-" + conversationId + ".md";
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.valueOf("text/markdown; charset=UTF-8"));
        headers.setContentDisposition(
                ContentDisposition.attachment().filename(filename, StandardCharsets.UTF_8).build());

        return ResponseEntity.ok().headers(headers).body(bytes);
    }

    // ==================== Agent 推理链 ====================

    /**
     * 获取消息的 Agent 推理链（agentTrace 字段）
     * GET /api/v2/chat/agent-trace/{messageId}
     */
    @GetMapping("/agent-trace/{messageId}")
    @Operation(summary = "获取 Agent 推理链", description = "获取消息对应的 Agent 推理链详情")
    public Result<Object> getAgentTrace(@Parameter(description = "消息ID") @PathVariable Long messageId) {
        return parseJsonField(messageId, QaMessage::getAgentTrace);
    }

    /**
     * 获取消息的答案句子级溯源（provenance 字段）
     * GET /api/v2/chat/provenance/{messageId}
     */
    @GetMapping("/provenance/{messageId}")
    @Operation(summary = "获取答案溯源", description = "获取消息答案的句子级溯源信息")
    public Result<Object> getProvenance(@Parameter(description = "消息ID") @PathVariable Long messageId) {
        return parseJsonField(messageId, QaMessage::getProvenance);
    }

    private Result<Object> parseJsonField(Long messageId, java.util.function.Function<QaMessage, String> fieldExtractor) {
        QaMessage message = qaMessageMapper.selectById(messageId);
        if (message == null) {
            return Result.error("消息不存在");
        }
        // 验证消息归属
        Long userId = userService.getCurrentUserId();
        QaConversation conv = qaConversationMapper.selectById(message.getConversationId());
        if (conv == null || !conv.getUserId().equals(userId)) {
            return Result.error("无权访问此消息");
        }

        String fieldValue = fieldExtractor.apply(message);
        if (fieldValue == null || fieldValue.isBlank()) {
            return Result.success(null);
        }
        try {
            return Result.success(JSON.parse(fieldValue));
        } catch (Exception e) {
            return Result.success(fieldValue);
        }
    }

    // ==================== Markdown 构建 ====================

    private String buildMarkdown(QaConversation conv, List<QaMessage> messages) {
        StringBuilder md = new StringBuilder();
        String exportTime = LocalDateTime.now().format(DT_FMT);
        String createTime = conv.getCreateTime() != null ? conv.getCreateTime().format(DT_FMT) : "-";
        String title = conv.getTitle() != null ? conv.getTitle() : "AgentCraft-Claw 对话";

        md.append("# ").append(title).append("\n\n");
        md.append("> **平台**: AgentCraft-Claw 智能文档问答  \n");
        md.append("> **创建时间**: ").append(createTime).append("  \n");
        md.append("> **导出时间**: ").append(exportTime).append("  \n");
        md.append("> **消息数量**: ").append(messages.size()).append("  \n\n");
        md.append("---\n\n");

        for (QaMessage msg : messages) {
            String time = msg.getCreateTime() != null ? msg.getCreateTime().format(DT_FMT) : "";
            if ("user".equals(msg.getRole())) {
                md.append("### 用户");
                if (!time.isEmpty()) md.append(" · `").append(time).append("`");
                md.append("\n\n");
                md.append(msg.getContent()).append("\n\n");
            } else {
                md.append("### AgentCraft-Claw");
                if (!time.isEmpty()) md.append(" · `").append(time).append("`");
                if (msg.getResponseTime() != null) {
                    md.append(" · ").append(msg.getResponseTime()).append("ms");
                }
                md.append("\n\n");
                md.append(msg.getContent()).append("\n\n");

                // 来源引用
                appendSources(md, msg.getSources());

                // Agent 推理链
                appendAgentTrace(md, msg.getAgentTrace());

                // 反馈标记
                if (msg.getFeedback() != null && msg.getFeedback() == 1) {
                    md.append("> 用户认为此回答有用\n\n");
                } else if (msg.getFeedback() != null && msg.getFeedback() == -1) {
                    md.append("> 用户认为此回答无用\n\n");
                }
            }
            md.append("---\n\n");
        }

        md.append("*本文档由 AgentCraft-Claw 自动生成。*\n");
        return md.toString();
    }

    private void appendSources(StringBuilder md, String sourcesJson) {
        if (sourcesJson == null || sourcesJson.isBlank()) return;
        try {
            JSONArray sources = JSON.parseArray(sourcesJson);
            if (sources == null || sources.isEmpty()) return;
            md.append("**参考来源**\n\n");
            for (int i = 0; i < sources.size(); i++) {
                com.alibaba.fastjson2.JSONObject s = sources.getJSONObject(i);
                String name = s.getString("name");
                String chapter = s.getString("chapter");
                Integer page = s.getInteger("pageNumber");
                md.append(i + 1).append(". 《").append(name != null ? name : "文档").append("》");
                if (chapter != null && !chapter.isBlank()) md.append(" · ").append(chapter);
                if (page != null && page > 0) md.append(" · 第 ").append(page).append(" 页");
                md.append("\n");
            }
            md.append("\n");
        } catch (Exception ignored) {
        }
    }

    private void appendAgentTrace(StringBuilder md, String agentTraceJson) {
        if (agentTraceJson == null || agentTraceJson.isBlank()) return;
        try {
            JSONArray trace = JSON.parseArray(agentTraceJson);
            if (trace == null || trace.isEmpty()) return;
            md.append("<details>\n<summary>Agent 推理链</summary>\n\n");
            for (int i = 0; i < trace.size(); i++) {
                com.alibaba.fastjson2.JSONObject step = trace.getJSONObject(i);
                md.append("**Step ").append(step.getIntValue("step")).append("**  \n");
                md.append("- Thought: ").append(step.getString("thought")).append("  \n");
                md.append("- Action: ").append(step.getString("action")).append("  \n");
                String obs = step.getString("observation");
                if (obs != null && !obs.isBlank()) {
                    md.append("- Observation: ").append(obs).append("  \n");
                }
                md.append("\n");
            }
            md.append("</details>\n\n");
        } catch (Exception ignored) {
        }
    }

    // ==================== DTO ====================

    @lombok.Data
    @Schema(name = "FeedbackDTO", description = "消息反馈请求")
    public static class FeedbackDTO {
        @Schema(description = "消息ID", required = true)
        @NotNull(message = "messageId 不能为空")
        private Long messageId;
        /** 1: 有用, -1: 无用, 0: 取消 */
        @Schema(description = "评分: 1有用, -1无用, 0取消", required = true)
        @NotNull(message = "rating 不能为空")
        @Min(value = -1, message = "rating 最小为 -1")
        @Max(value = 1, message = "rating 最大为 1")
        private Integer rating;
    }
}
