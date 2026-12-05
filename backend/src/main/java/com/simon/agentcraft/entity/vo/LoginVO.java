package com.simon.agentcraft.entity.vo;

import lombok.Builder;
import lombok.Data;
import lombok.ToString;

/**
 * 登录响应 VO
 */
@Data
@Builder
public class LoginVO {

    @ToString.Exclude
    private String token;

    private Long userId;

    private String username;

    private String nickname;

    private String avatar;

    private String role;
}
