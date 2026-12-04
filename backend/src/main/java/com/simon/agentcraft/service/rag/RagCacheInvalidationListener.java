package com.simon.agentcraft.service.rag;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * 知识库变化后失效答案缓存与意图缓存，避免继续回放基于旧文档的答案。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RagCacheInvalidationListener {

    private final RagCacheService ragCacheService;
    private final QueryIntentCacheService queryIntentCacheService;

    @TransactionalEventListener(fallbackExecution = true)
    public void onKnowledgeBaseChanged(KnowledgeBaseChangedEvent event) {
        try {
            ragCacheService.evictByKnowledgeBase(event.knowledgeBaseId());
            queryIntentCacheService.evictByKnowledgeBase(event.knowledgeBaseId());
        } catch (Exception e) {
            log.warn("[RAG Cache] 知识库变更后失效缓存失败: kbId={}", event.knowledgeBaseId(), e);
        }
    }
}
