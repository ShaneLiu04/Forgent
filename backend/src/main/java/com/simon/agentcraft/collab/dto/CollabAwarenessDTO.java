package com.simon.agentcraft.collab.dto;

import lombok.Data;

/**
 * 协作 Awareness 协议 DTO - 用户光标位置与在线状态
 */
@Data
public class CollabAwarenessDTO {

    /**
     * 用户 ID
     */
    private String userId;

    /**
     * 用户昵称
     */
    private String userName;

    /**
     * 用户头像颜色（用于区分不同用户光标）
     */
    private String color;

    /**
     * 光标绝对位置（字符偏移量）
     */
    private Integer cursorPosition;

    /**
     * 选区起始位置
     */
    private Integer selectionStart;

    /**
     * 选区结束位置
     */
    private Integer selectionEnd;

    /**
     * 用户状态：idle / editing / selecting
     */
    private String state;

    /**
     * 时间戳（毫秒）
     */
    private Long timestamp;

    public CollabAwarenessDTO() {
        this.timestamp = System.currentTimeMillis();
        this.state = "idle";
    }
}
