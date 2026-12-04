package com.simon.agentcraft.entity.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计消息列表 VO
 */
@Data
public class AuditMessageVO {

    private Long id;

    private Long conversationId;

    private Long userId;

    private String role;

    /** 内容预览（前120字符） */
    private String contentPreview;

    /** 来源数量 */
    private Integer sourcesCount;

    private Integer isFallback;

    private Integer feedback;

    private Integer responseTime;

    private LocalDateTime createTime;
}
