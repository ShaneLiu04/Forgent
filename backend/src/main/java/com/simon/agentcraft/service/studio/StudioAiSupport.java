package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.config.AiConfigHolder;
import com.simon.agentcraft.entity.dto.studio.StudioSource;
import com.simon.agentcraft.llm.resilience.ResilientChatModel;
import com.simon.agentcraft.service.rag.RetrievedChunk;
import com.simon.agentcraft.service.rag.VectorRetriever;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.messages.SystemMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.prompt.ChatOptions;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Studio 模块共用的模型调用与知识库检索。
 *
 * <p>熔断降级文案不是真实回答，这里统一转成 503 业务异常，避免被当作产出保存。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StudioAiSupport {

    public static final int MODEL_UNAVAILABLE = 503;
    private static final Pattern NUMBER = Pattern.compile("\\d+");
    private static final int SNIPPET_LENGTH = 240;

    private final AiConfigHolder aiConfigHolder;
    private final VectorRetriever vectorRetriever;

    public String complete(String system, String user) {
        return complete(system, Collections.emptyList(), user);
    }

    /**
     * @param history 交替的历史消息，role 为 user / assistant
     */
    public String complete(String system, List<Turn> history, String user) {
        return complete(system, history, user, null);
    }

    public String complete(String system, List<Turn> history, String user, Double temperature) {
        List<Message> messages = new ArrayList<>();
        if (StringUtils.isNotBlank(system)) {
            messages.add(new SystemMessage(system));
        }
        if (history != null) {
            for (Turn turn : history) {
                if (turn == null || StringUtils.isBlank(turn.content())) {
                    continue;
                }
                messages.add("assistant".equalsIgnoreCase(turn.role())
                        ? new AssistantMessage(turn.content())
                        : new UserMessage(turn.content()));
            }
        }
        messages.add(new UserMessage(user));

        ChatResponse response;
        try {
            Prompt prompt = temperature == null
                    ? new Prompt(messages)
                    : new Prompt(messages, ChatOptions.builder().temperature(temperature).build());
            response = aiConfigHolder.getChatModel().call(prompt);
        } catch (Exception e) {
            log.warn("[StudioAiSupport] 模型调用失败: {}", e.getMessage());
            throw new BusinessException(MODEL_UNAVAILABLE, "模型服务暂不可用，请检查 AI 配置后重试");
        }
        if (ResilientChatModel.isFallback(response)) {
            throw new BusinessException(MODEL_UNAVAILABLE, "模型服务暂不可用（已触发熔断降级），请稍后重试");
        }
        String text = response == null || response.getResult() == null
                ? null : response.getResult().getOutput().getText();
        if (StringUtils.isBlank(text)) {
            throw new BusinessException(MODEL_UNAVAILABLE, "模型未返回内容，请稍后重试");
        }
        return text.trim();
    }

    /** 检索失败（例如 Milvus 未就绪）时返回空列表，调用方按无上下文继续。 */
    public List<RetrievedChunk> retrieve(String query, List<Long> kbIds, int topK) {
        if (StringUtils.isBlank(query) || topK <= 0) {
            return Collections.emptyList();
        }
        try {
            List<RetrievedChunk> chunks = vectorRetriever.retrieve(query, null,
                    kbIds == null || kbIds.isEmpty() ? null : kbIds, topK);
            return chunks == null ? Collections.emptyList() : chunks;
        } catch (Exception e) {
            log.warn("[StudioAiSupport] 知识库检索失败，按无上下文继续: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    public static String formatContext(List<RetrievedChunk> chunks) {
        if (chunks == null || chunks.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk c = chunks.get(i);
            sb.append('[').append(i + 1).append("] ");
            if (StringUtils.isNotBlank(c.getSourceName())) {
                sb.append('《').append(c.getSourceName()).append("》 ");
            }
            sb.append(StringUtils.defaultString(c.getContent()).trim()).append("\n\n");
        }
        return sb.toString().trim();
    }

    public static List<StudioSource> toSources(List<RetrievedChunk> chunks) {
        if (chunks == null) {
            return Collections.emptyList();
        }
        List<StudioSource> sources = new ArrayList<>(chunks.size());
        for (int i = 0; i < chunks.size(); i++) {
            RetrievedChunk c = chunks.get(i);
            StudioSource s = new StudioSource();
            s.setIndex(i + 1);
            s.setKbId(c.getKnowledgeBaseId());
            s.setSourceName(c.getSourceName());
            s.setChapter(c.getChapter());
            s.setPage(c.getPageNumber() > 0 ? c.getPageNumber() : null);
            s.setScore(c.getScore());
            s.setSnippet(StringUtils.abbreviate(StringUtils.normalizeSpace(c.getContent()), SNIPPET_LENGTH));
            sources.add(s);
        }
        return sources;
    }

    /** 兼容 JSON 数组 "[1,2]" 与逗号分隔 "1,2" 两种存储格式。 */
    public static List<Long> parseIds(String raw) {
        if (StringUtils.isBlank(raw)) {
            return Collections.emptyList();
        }
        List<Long> ids = new ArrayList<>();
        Matcher m = NUMBER.matcher(raw);
        while (m.find()) {
            try {
                ids.add(Long.parseLong(m.group()));
            } catch (NumberFormatException ignored) {
                // 超长数字不是合法 ID
            }
        }
        return ids.stream().filter(Objects::nonNull).distinct().toList();
    }

    public static String toJsonIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return null;
        }
        return "[" + String.join(",", ids.stream().filter(Objects::nonNull).distinct().map(String::valueOf).toList()) + "]";
    }

    public record Turn(String role, String content) {
    }
}
