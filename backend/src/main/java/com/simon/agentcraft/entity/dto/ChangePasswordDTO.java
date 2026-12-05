package com.simon.agentcraft.entity.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.ToString;

/**
 * 修改当前登录用户密码请求
 */
@Data
public class ChangePasswordDTO {

    @NotBlank(message = "当前密码不能为空")
    @Size(max = 128, message = "密码长度不能超过 128")
    @ToString.Exclude
    private String oldPassword;

    @NotBlank(message = "新密码不能为空")
    @Size(min = 8, max = 64, message = "密码长度为8-64位")
    @ToString.Exclude
    private String newPassword;
}
