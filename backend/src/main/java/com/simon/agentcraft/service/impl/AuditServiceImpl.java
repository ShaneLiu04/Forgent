package com.simon.agentcraft.service.impl;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.entity.dto.AuditExportRequestDTO;
import com.simon.agentcraft.entity.dto.AuditQueryDTO;
import com.simon.agentcraft.entity.vo.AuditMessageVO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import com.simon.agentcraft.service.AuditService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 统一审计中心服务实现
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuditServiceImpl implements AuditService {

    private final QaMessageMapper qaMessageMapper;
    private final QaConversationMapper qaConversationMapper;

    private static final int PREVIEW_MAX_LEN = 120;
    private static final int EXPORT_MAX_RECORDS = 50_000;
    private static final Pattern MOBILE_PATTERN = Pattern.compile("\\b1[3-9]\\d{9}\\b");
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Override
    public PageVO<AuditMessageVO> queryMessages(AuditQueryDTO dto) {
        if (dto == null) {
            dto = new AuditQueryDTO();
        }

        List<Long> conversationIds = resolveConversationIds(dto);
        if (conversationIds != null && conversationIds.isEmpty()) {
            return emptyPageVO(dto);
        }

        LambdaQueryWrapper<QaMessage> wrapper = buildMessageWrapper(dto, conversationIds);
        Page<QaMessage> page = new Page<>(dto.getPage() == null || dto.getPage() < 1 ? 1 : dto.getPage(),
                dto.getSize() == null || dto.getSize() < 1 ? 20 : dto.getSize());
        page = qaMessageMapper.selectPage(page, wrapper);

        Map<Long, QaConversation> conversationMap = batchLoadConversations(page.getRecords());

        List<AuditMessageVO> records = page.getRecords().stream()
                .map(msg -> convertToVO(msg, conversationMap.get(msg.getConversationId())))
                .toList();

        Page<AuditMessageVO> resultPage = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        resultPage.setRecords(records);
        resultPage.setPages(page.getPages());
        return PageVO.of(resultPage);
    }

    @Override
    public byte[] exportMessages(AuditExportRequestDTO dto) {
        if (dto == null || dto.getFilters() == null) {
            throw new IllegalArgumentException("导出参数不能为空");
        }

        String format = StringUtils.defaultIfBlank(dto.getFormat(), "csv");
        AuditQueryDTO filters = dto.getFilters();

        List<Long> conversationIds = resolveConversationIds(filters);
        if (conversationIds != null && conversationIds.isEmpty()) {
            return switch (format.toLowerCase()) {
                case "csv" -> exportCsv(Collections.emptyList());
                case "json" -> exportJson(Collections.emptyList());
                default -> throw new IllegalArgumentException("不支持的导出格式: " + format);
            };
        }

        LambdaQueryWrapper<QaMessage> wrapper = buildMessageWrapper(filters, conversationIds);
        Page<QaMessage> page = new Page<>(1, EXPORT_MAX_RECORDS);
        page = qaMessageMapper.selectPage(page, wrapper);

        Map<Long, QaConversation> conversationMap = batchLoadConversations(page.getRecords());
        List<ExportRecord> records = page.getRecords().stream()
                .map(msg -> {
                    QaConversation conv = conversationMap.get(msg.getConversationId());
                    return new ExportRecord(msg, conv != null ? conv.getUserId() : null);
                })
                .toList();

        return switch (format.toLowerCase()) {
            case "csv" -> exportCsv(records);
            case "json" -> exportJson(records);
            default -> throw new IllegalArgumentException("不支持的导出格式: " + format);
        };
    }

    /**
     * 根据 userId / conversationId 解析需要查询的会话ID集合
     *
     * @return null 表示无会话过滤；空集合表示无匹配会话
     */
    private List<Long> resolveConversationIds(AuditQueryDTO dto) {
        List<Long> conversationIds = null;

        if (dto.getUserId() != null) {
            List<QaConversation> conversations = qaConversationMapper.selectList(
                    new LambdaQueryWrapper<QaConversation>()
                            .eq(QaConversation::getUserId, dto.getUserId())
                            .eq(QaConversation::getDeleted, 0));
            conversationIds = new ArrayList<>(conversations.stream().map(QaConversation::getId).toList());
            if (conversationIds.isEmpty()) {
                return Collections.emptyList();
            }
        }

        if (dto.getConversationId() != null) {
            if (conversationIds == null) {
                conversationIds = Collections.singletonList(dto.getConversationId());
            } else {
                if (!conversationIds.contains(dto.getConversationId())) {
                    return Collections.emptyList();
                }
                conversationIds = Collections.singletonList(dto.getConversationId());
            }
        }

        return conversationIds;
    }

    private LambdaQueryWrapper<QaMessage> buildMessageWrapper(AuditQueryDTO dto, List<Long> conversationIds) {
        LambdaQueryWrapper<QaMessage> wrapper = new LambdaQueryWrapper<>();

        if (conversationIds != null && !conversationIds.isEmpty()) {
            wrapper.in(QaMessage::getConversationId, conversationIds);
        }
        if (dto.getStartTime() != null) {
            wrapper.ge(QaMessage::getCreateTime, dto.getStartTime());
        }
        if (dto.getEndTime() != null) {
            wrapper.le(QaMessage::getCreateTime, dto.getEndTime());
        }
        if (Boolean.TRUE.equals(dto.getFallbackOnly())) {
            wrapper.eq(QaMessage::getIsFallback, 1);
        }
        if (dto.getFeedback() != null) {
            wrapper.eq(QaMessage::getFeedback, dto.getFeedback());
        }
        if (StringUtils.isNotBlank(dto.getKeyword())) {
            wrapper.like(QaMessage::getContent, dto.getKeyword());
        }

        wrapper.orderByDesc(QaMessage::getCreateTime);
        return wrapper;
    }

    private Map<Long, QaConversation> batchLoadConversations(List<QaMessage> messages) {
        List<Long> needConversationIds = messages.stream()
                .map(QaMessage::getConversationId)
                .distinct()
                .toList();
        if (needConversationIds.isEmpty()) {
            return new HashMap<>();
        }
        List<QaConversation> conversations = qaConversationMapper.selectBatchIds(needConversationIds);
        return conversations.stream()
                .collect(Collectors.toMap(QaConversation::getId, c -> c, (a, b) -> a));
    }

    private PageVO<AuditMessageVO> emptyPageVO(AuditQueryDTO dto) {
        Page<AuditMessageVO> emptyPage = new Page<>(
                dto.getPage() == null || dto.getPage() < 1 ? 1 : dto.getPage(),
                dto.getSize() == null || dto.getSize() < 1 ? 20 : dto.getSize(), 0);
        emptyPage.setRecords(Collections.emptyList());
        return PageVO.of(emptyPage);
    }

    private AuditMessageVO convertToVO(QaMessage msg, QaConversation conv) {
        AuditMessageVO vo = new AuditMessageVO();
        vo.setId(msg.getId());
        vo.setConversationId(msg.getConversationId());
        vo.setUserId(conv != null ? conv.getUserId() : null);
        vo.setRole(msg.getRole());
        vo.setContentPreview(buildPreview(msg.getContent()));
        vo.setSourcesCount(parseSourcesCount(msg.getSources()));
        vo.setIsFallback(msg.getIsFallback());
        vo.setFeedback(msg.getFeedback());
        vo.setResponseTime(msg.getResponseTime());
        vo.setCreateTime(msg.getCreateTime());
        return vo;
    }

    private String buildPreview(String content) {
        if (StringUtils.isBlank(content)) {
            return "";
        }
        if (content.length() <= PREVIEW_MAX_LEN) {
            return content;
        }
        return content.substring(0, PREVIEW_MAX_LEN) + "...";
    }

    private Integer parseSourcesCount(String sources) {
        if (StringUtils.isBlank(sources)) {
            return 0;
        }
        try {
            JSONArray array = JSON.parseArray(sources);
            return array == null ? 0 : array.size();
        } catch (Exception e) {
            return 0;
        }
    }

    private byte[] exportCsv(List<ExportRecord> records) {
        StringBuilder sb = new StringBuilder();
        // UTF-8 BOM
        sb.append('\uFEFF');
        sb.append("id,conversationId,userId,role,createTime,content,isFallback,feedback,responseTime,sourcesCount\n");

        for (ExportRecord r : records) {
            sb.append(escapeCsv(String.valueOf(r.message.getId()))).append(',');
            sb.append(escapeCsv(String.valueOf(r.message.getConversationId()))).append(',');
            sb.append(escapeCsv(String.valueOf(r.userId))).append(',');
            sb.append(escapeCsv(r.message.getRole())).append(',');
            sb.append(escapeCsv(r.message.getCreateTime() != null ? r.message.getCreateTime().format(DT_FMT) : "")).append(',');
            sb.append(escapeCsv(maskSensitive(r.message.getContent()))).append(',');
            sb.append(escapeCsv(String.valueOf(r.message.getIsFallback()))).append(',');
            sb.append(escapeCsv(String.valueOf(r.message.getFeedback()))).append(',');
            sb.append(escapeCsv(String.valueOf(r.message.getResponseTime()))).append(',');
            sb.append(escapeCsv(String.valueOf(parseSourcesCount(r.message.getSources())))).append('\n');
        }

        return sb.toString().getBytes(StandardCharsets.UTF_8);
    }

    private byte[] exportJson(List<ExportRecord> records) {
        List<Map<String, Object>> list = new ArrayList<>();
        for (ExportRecord r : records) {
            Map<String, Object> map = new HashMap<>();
            map.put("id", r.message.getId());
            map.put("conversationId", r.message.getConversationId());
            map.put("userId", r.userId);
            map.put("role", r.message.getRole());
            map.put("createTime", r.message.getCreateTime() != null ? r.message.getCreateTime().format(DT_FMT) : null);
            map.put("content", maskSensitive(r.message.getContent()));
            map.put("isFallback", r.message.getIsFallback());
            map.put("feedback", r.message.getFeedback());
            map.put("responseTime", r.message.getResponseTime());
            map.put("sourcesCount", parseSourcesCount(r.message.getSources()));
            map.put("sources", parseJson(r.message.getSources()));
            map.put("provenance", parseJson(r.message.getProvenance()));
            map.put("agentTrace", parseJson(r.message.getAgentTrace()));
            map.put("mcpCalls", parseJson(r.message.getMcpCalls()));
            map.put("reflectionLog", parseJson(r.message.getReflectionLog()));
            list.add(map);
        }
        return JSON.toJSONBytes(list);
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

    private String escapeCsv(String value) {
        if (value == null) {
            return "";
        }
        // 包含逗号、引号或换行时需要加引号并转义
        if (value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    /**
     * 脱敏处理：手机号与邮箱替换为 ***
     */
    String maskSensitive(String content) {
        if (StringUtils.isBlank(content)) {
            return content;
        }
        String result = content;
        Matcher mobileMatcher = MOBILE_PATTERN.matcher(result);
        result = mobileMatcher.replaceAll("***");
        Matcher emailMatcher = EMAIL_PATTERN.matcher(result);
        result = emailMatcher.replaceAll("***");
        return result;
    }

    /**
     * 导出用内部记录，保留原始消息与会话用户ID
     */
    private record ExportRecord(QaMessage message, Long userId) {
    }
}
