package com.simon.agentcraft.service.rag;

/**
 * 知识库内容发生变化（新版本发布、版本回滚、知识库删除）。
 * 事务内发布时，监听方在事务提交后才处理。
 */
public record KnowledgeBaseChangedEvent(Long knowledgeBaseId) {
}
