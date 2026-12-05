package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.ToString;

import java.time.LocalDateTime;

/**
 * 系统用户实体
 */
@Data
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    @JsonIgnore
    @ToString.Exclude
    private String password;

    private String nickname;

    private String avatar;

    /** 角色: admin/user */
    private String role;

    private String phone;

    private String email;

    private Integer phoneVerified;

    private Integer emailVerified;

    /** 用户偏好 JSON 字段（领域、语言风格等） */
    private String preference;

    private Integer status;

    private LocalDateTime lastLogin;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
