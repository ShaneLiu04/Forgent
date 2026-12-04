package com.simon.agentcraft.openclaw;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.result.ResultCode;
import com.simon.agentcraft.openclaw.api.OpenClawRequest;
import com.simon.agentcraft.openclaw.api.OpenClawResponse;
import com.simon.agentcraft.openclaw.interop.AgentCallbackHandler;
import com.simon.agentcraft.openclaw.interop.AgentInteropProtocol;
import com.simon.agentcraft.openclaw.interop.AgentRegistryService;
import com.simon.agentcraft.openclaw.interop.AgentTaskDelegator;
import com.simon.agentcraft.openclaw.interop.CallbackSignature;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * OpenClaw 接入控制器
 *
 * <p>外部 Agent / 系统通过 HTTP 提交任务，需携带 API Key（Header X-API-Key）。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/openclaw")
@RequiredArgsConstructor
public class OpenClawController {

    private final OpenClawGateway openClawGateway;
    private final AgentRegistryService registryService;
    private final AgentTaskDelegator taskDelegator;
    private final AgentCallbackHandler callbackHandler;

    @Value("${agentcraft.openclaw.api-key:}")
    private String configuredApiKey;

    @Value("${agentcraft.openclaw.hmac-secret:}")
    private String signatureSecret;

    /**
     * 提交任务
     */
    @PostMapping("/tasks")
    public Result<OpenClawResponse> submitTask(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @Valid @RequestBody OpenClawRequest request) {
        if (!isApiKeyValid(apiKey)) {
            return Result.error(ResultCode.UNAUTHORIZED.getCode(), "OpenClaw API Key 无效或未配置");
        }
        OpenClawResponse response = openClawGateway.submit(request);
        return Result.success(response);
    }

    /**
     * 外部 Agent 注册
     *
     * <p>需同时携带 JWT Token（Spring Security 认证）与 X-API-Key。</p>
     */
    @PostMapping("/agents/register")
    public Result<String> registerAgent(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @Valid @RequestBody AgentInteropProtocol.AgentRegistration request) {
        if (!isApiKeyValid(apiKey)) {
            return Result.error(ResultCode.UNAUTHORIZED.getCode(), "OpenClaw API Key 无效或未配置");
        }
        registryService.register(request);
        return Result.success("Agent 注册成功: " + request.getAgentId());
    }

    /**
     * 注销外部 Agent
     */
    @DeleteMapping("/agents/{agentId}")
    public Result<String> unregisterAgent(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @PathVariable String agentId) {
        if (!isApiKeyValid(apiKey)) {
            return Result.error(ResultCode.UNAUTHORIZED.getCode(), "OpenClaw API Key 无效或未配置");
        }
        registryService.unregister(agentId);
        return Result.success("Agent 注销成功: " + agentId);
    }

    /**
     * 列出已注册的外部 Agent
     */
    @GetMapping("/agents")
    public Result<List<AgentInteropProtocol.AgentRegistration>> listAgents(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey) {
        if (!isApiKeyValid(apiKey)) {
            return Result.error(ResultCode.UNAUTHORIZED.getCode(), "OpenClaw API Key 无效或未配置");
        }
        return Result.success(registryService.listAll());
    }

    /**
     * 委托任务给指定 Agent 平台
     */
    @PostMapping("/agents/delegate")
    public Result<AgentInteropProtocol.AgentTaskResult> delegateTask(
            @RequestHeader(value = "X-API-Key", required = false) String apiKey,
            @Valid @RequestBody AgentInteropProtocol.AgentTask task) {
        if (!isApiKeyValid(apiKey)) {
            return Result.error(ResultCode.UNAUTHORIZED.getCode(), "OpenClaw API Key 无效或未配置");
        }
        AgentInteropProtocol.AgentTaskResult result = taskDelegator.delegate(task);
        return Result.success(result);
    }

    /**
     * 接收外部 Agent 回调结果
     *
     * <p>签名规则见 {@link CallbackSignature}；未配置 OPENCLAW_HMAC_SECRET 时拒绝一切回调。</p>
     */
    @PostMapping("/agents/callback")
    public Result<String> receiveCallback(
            @RequestHeader(value = "X-Signature", required = false) String signature,
            @RequestHeader(value = "X-Timestamp", required = false) String timestamp,
            @RequestHeader(value = "X-Agent-Id", required = false) String agentId,
            @Valid @RequestBody AgentInteropProtocol.AgentTaskResult result) {
        if (!StringUtils.hasText(agentId)) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "缺少 X-Agent-Id Header");
        }
        if (!StringUtils.hasText(signature) || !StringUtils.hasText(timestamp)) {
            return Result.error(ResultCode.PARAM_ERROR.getCode(), "缺少 X-Signature / X-Timestamp Header");
        }
        if (!StringUtils.hasText(signatureSecret)) {
            log.warn("[OpenClawController] 未配置 agentcraft.openclaw.hmac-secret，拒绝回调 agentId={}", agentId);
            return Result.error(ResultCode.UNAUTHORIZED.getCode(), "回调签名密钥未配置");
        }
        long now = System.currentTimeMillis() / 1000;
        if (!CallbackSignature.verify(signatureSecret, agentId, timestamp, signature, result,
                now, CallbackSignature.DEFAULT_WINDOW_SECONDS)) {
            return Result.error(ResultCode.UNAUTHORIZED.getCode(), "回调签名校验失败");
        }
        callbackHandler.handleCallback(agentId, result);
        return Result.success("回调已接收");
    }

    private boolean isApiKeyValid(String apiKey) {
        return StringUtils.hasText(configuredApiKey)
                && StringUtils.hasText(apiKey)
                && MessageDigest.isEqual(
                        configuredApiKey.getBytes(StandardCharsets.UTF_8),
                        apiKey.getBytes(StandardCharsets.UTF_8));
    }
}
