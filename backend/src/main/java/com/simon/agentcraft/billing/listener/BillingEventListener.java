package com.simon.agentcraft.billing.listener;

import com.simon.agentcraft.billing.service.BillingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * 计费事件监听器
 * 监听系统内的 Token 使用、RAG 查询、文档上传等事件，自动触发计费
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class BillingEventListener {

    private final BillingService billingService;

    /**
     * 监听 LLM Token 使用事件
     * 由 LlmCostTrackingService 发布
     */
    @Async
    @EventListener(condition = "#event.containsKey('eventType') && #event['eventType'] == 'LLM_TOKEN_USED'")
    public void onLlmTokenUsed(Map<String, Object> event) {
        try {
            String userId = String.valueOf(event.get("userId"));
            String tenantId = event.get("tenantId") != null ? String.valueOf(event.get("tenantId")) : null;
            long inputTokens = ((Number) event.getOrDefault("inputTokens", 0)).longValue();
            long outputTokens = ((Number) event.getOrDefault("outputTokens", 0)).longValue();
            String model = (String) event.getOrDefault("model", "qwen-plus");

            billingService.chargeToken(userId, tenantId, inputTokens, outputTokens, model);
            log.debug("[计费监听] LLM Token 使用事件处理完成: user={}, model={}", userId, model);
        } catch (Exception e) {
            log.error("[计费监听] LLM Token 使用事件处理失败", e);
        }
    }

    /**
     * 监听 RAG 查询事件
     * 由 RagPipeline 发布
     */
    @Async
    @EventListener(condition = "#event.containsKey('eventType') && #event['eventType'] == 'RAG_QUERY'")
    public void onRagQuery(Map<String, Object> event) {
        try {
            String userId = String.valueOf(event.get("userId"));
            String tenantId = event.get("tenantId") != null ? String.valueOf(event.get("tenantId")) : null;

            billingService.chargeFeature(userId, tenantId, "rag_query");
            log.debug("[计费监听] RAG 查询事件处理完成: user={}", userId);
        } catch (Exception e) {
            log.error("[计费监听] RAG 查询事件处理失败", e);
        }
    }

    /**
     * 监听文档上传事件
     * 由 KnowledgeBaseService 发布
     */
    @Async
    @EventListener(condition = "#event.containsKey('eventType') && #event['eventType'] == 'KNOWLEDGE_UPLOAD'")
    public void onKnowledgeUpload(Map<String, Object> event) {
        try {
            String userId = String.valueOf(event.get("userId"));
            String tenantId = event.get("tenantId") != null ? String.valueOf(event.get("tenantId")) : null;

            billingService.chargeFeature(userId, tenantId, "knowledge_upload");
            log.debug("[计费监听] 文档上传事件处理完成: user={}", userId);
        } catch (Exception e) {
            log.error("[计费监听] 文档上传事件处理失败", e);
        }
    }

    /**
     * 监听文档解析事件
     */
    @Async
    @EventListener(condition = "#event.containsKey('eventType') && #event['eventType'] == 'DOC_PARSE'")
    public void onDocParse(Map<String, Object> event) {
        try {
            String userId = String.valueOf(event.get("userId"));
            String tenantId = event.get("tenantId") != null ? String.valueOf(event.get("tenantId")) : null;

            billingService.chargeFeature(userId, tenantId, "doc_parse");
            log.debug("[计费监听] 文档解析事件处理完成: user={}", userId);
        } catch (Exception e) {
            log.error("[计费监听] 文档解析事件处理失败", e);
        }
    }

    /**
     * 监听联网搜索事件
     */
    @Async
    @EventListener(condition = "#event.containsKey('eventType') && #event['eventType'] == 'WEB_SEARCH'")
    public void onWebSearch(Map<String, Object> event) {
        try {
            String userId = String.valueOf(event.get("userId"));
            String tenantId = event.get("tenantId") != null ? String.valueOf(event.get("tenantId")) : null;

            billingService.chargeFeature(userId, tenantId, "web_search");
            log.debug("[计费监听] 联网搜索事件处理完成: user={}", userId);
        } catch (Exception e) {
            log.error("[计费监听] 联网搜索事件处理失败", e);
        }
    }
}
