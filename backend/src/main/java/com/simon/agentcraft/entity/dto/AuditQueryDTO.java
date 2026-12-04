package com.simon.agentcraft.entity.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审计消息查询条件
 */
@Data
public class AuditQueryDTO {

    /** 开始时间 */
    private LocalDateTime startTime;

    /** 结束时间 */
    private LocalDateTime endTime;

    /** 用户ID */
    private Long userId;

    /** 会话ID */
    private Long conversationId;

    /** 仅查询兜底回答 */
    private Boolean fallbackOnly;

    /** 反馈: 1有用 -1无用 0未评 */
    private Integer feedback;

    /** 内容关键字 */
    private String keyword;

    /** 页码 */
    @Min(value = 1, message = "页码必须 >= 1")
    private Integer page = 1;

    /** 每页大小 */
    @Min(value = 1, message = "每页大小必须 >= 1")
    @Max(value = 200, message = "每页大小必须 <= 200")
    private Integer size = 20;
}
