package com.simon.agentcraft.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 发送绑定验证码请求
 */
@Data
public class SendBindCodeDTO {

    @NotBlank(message = "目标不能为空")
    private String target;

    @NotBlank(message = "类型不能为空")
    @Pattern(regexp = "^(phone|email)$", message = "类型只能是 phone 或 email")
    private String type;
}
