package com.simon.agentcraft.security.rbac.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户-角色关联表
 */
@Data
@TableName("sys_user_role")
public class UserRole {

    private Long userId;

    private Long roleId;

    /** 授权时间 */
    private LocalDateTime grantedAt;

    /** 授权人（管理员ID） */
    private Long grantedBy;

    private LocalDateTime createTime;
}
