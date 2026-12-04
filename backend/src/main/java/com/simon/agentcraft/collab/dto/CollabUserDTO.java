package com.simon.agentcraft.collab.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 协作用户信息 DTO
 */
@Data
public class CollabUserDTO {

    /**
     * 用户 ID
     */
    private String userId;

    /**
     * 用户昵称
     */
    private String userName;

    /**
     * 用户头像颜色
     */
    private String color;

    /**
     * 加入协作时间
     */
    private LocalDateTime joinTime;

    /**
     * 最后活跃时间
     */
    private LocalDateTime lastActiveTime;

    /**
     * 是否正在编辑
     */
    private Boolean isEditing;

    /**
     * 当前光标位置
     */
    private Integer cursorPosition;

    public static CollabUserDTO fromAwareness(CollabAwarenessDTO awareness, String userName) {
        CollabUserDTO dto = new CollabUserDTO();
        dto.setUserId(awareness.getUserId());
        dto.setUserName(userName);
        dto.setColor(awareness.getColor());
        dto.setCursorPosition(awareness.getCursorPosition());
        dto.setIsEditing("editing".equals(awareness.getState()));
        dto.setJoinTime(LocalDateTime.now());
        dto.setLastActiveTime(LocalDateTime.now());
        return dto;
    }
}
