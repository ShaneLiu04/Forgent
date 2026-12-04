package com.simon.agentcraft.service.impl;

import com.simon.agentcraft.entity.QaConversation;
import com.simon.agentcraft.entity.QaMessage;
import com.simon.agentcraft.entity.dto.AuditExportRequestDTO;
import com.simon.agentcraft.entity.dto.AuditQueryDTO;
import com.simon.agentcraft.entity.vo.AuditMessageVO;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.mapper.QaConversationMapper;
import com.simon.agentcraft.mapper.QaMessageMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * AuditServiceImpl 单元测试
 */
@ExtendWith(MockitoExtension.class)
class AuditServiceImplTest {

    @Mock
    private QaMessageMapper qaMessageMapper;

    @Mock
    private QaConversationMapper qaConversationMapper;

    @InjectMocks
    private AuditServiceImpl auditService;

    private QaMessage sampleMessage;

    @BeforeEach
    void setUp() {
        sampleMessage = new QaMessage();
        sampleMessage.setId(1L);
        sampleMessage.setConversationId(10L);
        sampleMessage.setRole("assistant");
        sampleMessage.setContent("联系人电话 13800138000，邮箱 user@example.com，请查收。");
        sampleMessage.setSources("[{\"name\":\"doc1\"},{\"name\":\"doc2\"}]");
        sampleMessage.setIsFallback(0);
        sampleMessage.setFeedback(1);
        sampleMessage.setResponseTime(1234);
        sampleMessage.setCreateTime(LocalDateTime.of(2024, 1, 1, 12, 0, 0));
    }

    @Test
    void shouldMaskMobileAndEmail() {
        String raw = "我的手机号是 13812345678，邮箱是 test@mail.com，请保密。";
        String masked = auditService.maskSensitive(raw);
        assertThat(masked).doesNotContain("13812345678", "test@mail.com");
        assertThat(masked).contains("***");
    }

    @Test
    void shouldReturnOriginalWhenNoSensitiveInfo() {
        String raw = "这是一个普通的回答内容。";
        assertThat(auditService.maskSensitive(raw)).isEqualTo(raw);
    }

    @Test
    void shouldExportCsvWithMaskedContent() {
        // 构造分页结果
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<QaMessage> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, 20, 1);
        page.setRecords(List.of(sampleMessage));

        when(qaMessageMapper.selectPage(any(), any())).thenReturn(page);

        QaConversation conversation = new QaConversation();
        conversation.setId(10L);
        conversation.setUserId(100L);
        when(qaConversationMapper.selectBatchIds(List.of(10L))).thenReturn(List.of(conversation));

        AuditExportRequestDTO exportDto = new AuditExportRequestDTO();
        exportDto.setFormat("csv");
        AuditQueryDTO filters = new AuditQueryDTO();
        exportDto.setFilters(filters);

        byte[] bytes = auditService.exportMessages(exportDto);
        String csv = new String(bytes, StandardCharsets.UTF_8);

        assertThat(csv).startsWith("\uFEFF");
        assertThat(csv).contains("id,conversationId,userId,role,createTime,content,isFallback,feedback,responseTime,sourcesCount");
        assertThat(csv).doesNotContain("13800138000", "user@example.com");
        assertThat(csv).contains("***");
        assertThat(csv).contains(",2");
    }

    @Test
    void shouldExportJsonWithMaskedContent() {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<QaMessage> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(1, 20, 1);
        page.setRecords(List.of(sampleMessage));

        when(qaMessageMapper.selectPage(any(), any())).thenReturn(page);

        QaConversation conversation = new QaConversation();
        conversation.setId(10L);
        conversation.setUserId(100L);
        when(qaConversationMapper.selectBatchIds(List.of(10L))).thenReturn(List.of(conversation));

        AuditExportRequestDTO exportDto = new AuditExportRequestDTO();
        exportDto.setFormat("json");
        AuditQueryDTO filters = new AuditQueryDTO();
        exportDto.setFilters(filters);

        byte[] bytes = auditService.exportMessages(exportDto);
        String json = new String(bytes, StandardCharsets.UTF_8);

        assertThat(json).startsWith("[");
        assertThat(json).contains("\"content\"");
        assertThat(json).contains("***");
        assertThat(json).doesNotContain("13800138000", "user@example.com");
    }

    @Test
    void shouldReturnEmptyPageWhenUserHasNoConversations() {
        AuditQueryDTO dto = new AuditQueryDTO();
        dto.setUserId(999L);

        when(qaConversationMapper.selectList(any())).thenReturn(Collections.emptyList());

        PageVO<AuditMessageVO> result = auditService.queryMessages(dto);
        assertThat(result.getTotal()).isZero();
        assertThat(result.getRecords()).isEmpty();
    }
}
