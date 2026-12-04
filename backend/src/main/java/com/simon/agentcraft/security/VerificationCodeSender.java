package com.simon.agentcraft.security;

/**
 * 验证码投递通道（邮件 / 短信）。注册一个实现为 Spring Bean 即可启用。
 */
public interface VerificationCodeSender {

    void send(String scope, String target, String code);
}
