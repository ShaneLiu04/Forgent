package com.simon.agentcraft.service.impl;

import com.alibaba.fastjson2.JSON;
import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.mapper.CraftMapper;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.service.TraceService;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

/**
 * 消息与 Craft 轨迹追踪服务实现
 */
@Service
@RequiredArgsConstructor
public class TraceServiceImpl implements TraceService {

    private final QaMessageMapper qaMessageMapper;
    private final QaConversationMapper qaConversationMapper;
    private final CraftMapper craftMapper;

    @Override
    public Map<String, Object> getMessageTrace(Long messageId, Long currentUserId) {
        QaMessage message = qaMessageMapper.selectById(messageId);
        if (message == null) {
            throw new BusinessException(ResultCode.MESSAGE_NOT_FOUND);
        }

        QaConversation conversation = qaConversationMapper.selectById(message.getConversationId());
        if (conversation == null || !conversation.getUserId().equals(currentUserId)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("messageId", message.getId());
        result.put("conversationId", message.getConversationId());
        result.put("role", message.getRole());
        result.put("contentPreview", buildPreview(message.getContent()));
        result.put("agentTrace", parseJson(message.getAgentTrace()));
        result.put("mcpCalls", parseJson(message.getMcpCalls()));
        result.put("reflectionLog", parseJson(message.getReflectionLog()));
        result.put("provenance", parseJson(message.getProvenance()));
        result.put("sources", parseJson(message.getSources()));

        Map<String, Object> retrievalSummary = new HashMap<>();
        retrievalSummary.put("isFallback", message.getIsFallback() != null && message.getIsFallback() == 1);
        retrievalSummary.put("responseTime", message.getResponseTime());
        result.put("retrievalSummary", retrievalSummary);

        return result;
    }

    @Override
    public Map<String, Object> getCraftTrace(String craftId, Long currentUserId) {
        Craft craft = craftMapper.selectByCraftId(craftId);
        if (craft == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        if (!craft.getUserId().equals(currentUserId)) {
            throw new BusinessException(ResultCode.FORBIDDEN);
        }

        Map<String, Object> result = new HashMap<>();
        result.put("craftId", craft.getCraftId());
        result.put("goal", craft.getGoal());
        result.put("executionMode", craft.getExecutionMode());
        result.put("status", craft.getStatus());
        result.put("trace", parseJson(craft.getTrace()));
        result.put("agents", parseJson(craft.getAgents()));
        result.put("tools", parseJson(craft.getTools()));
        result.put("tokenUsed", craft.getTokenUsed());
        result.put("elapsedMs", craft.getElapsedMs());
        result.put("createTime", craft.getCreateTime());
        return result;
    }

    private String buildPreview(String content) {
        if (StringUtils.isBlank(content)) {
            return "";
        }
        if (content.length() <= 120) {
            return content;
        }
        return content.substring(0, 120) + "...";
    }

    private Object parseJson(String json) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            return JSON.parse(json);
        } catch (Exception e) {
            return json;
        }
    }
}
