package com.simon.agentcraft.openapi;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * API Key 管理控制器
 * <p>提供 API Key 的生成、撤销、查询等管理接口，仅管理员可访问。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/api-keys")
@RequiredArgsConstructor
@Tag(name = "API Key 管理", description = "API Key 生成、撤销与查询")
@SecurityRequirement(name = "bearerAuth")
public class ApiKeyController {

    private final ApiKeyService apiKeyService;
    private final UserService userService;

    /**
     * 生成 API Key
     * POST /api/admin/api-keys
     */
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "生成 API Key", description = "为指定租户生成新的 API Key，明文仅返回一次")
    public Result<ApiKeyService.ApiKeyGenerateResult> generate(@Valid @RequestBody GenerateApiKeyDTO dto) {
        Long userId = userService.getCurrentUserId();
        ApiKeyService.ApiKeyGenerateResult result = apiKeyService.generateApiKey(
                dto.getTenantId(), userId, dto.getName(), dto.getScopes());
        log.info("[ApiKeyController] 生成 API Key: tenantId={}, name={}", dto.getTenantId(), dto.getName());
        return Result.success(result);
    }

    /**
     * 撤销 API Key
     * DELETE /api/admin/api-keys/{id}
     */
    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "撤销 API Key", description = "撤销指定 ID 的 API Key")
    public Result<Void> revoke(@Parameter(description = "API Key ID") @PathVariable Long id) {
        apiKeyService.revokeApiKey(id);
        log.info("[ApiKeyController] 撤销 API Key: id={}", id);
        return Result.success();
    }

    /**
     * 列出 API Key
     * GET /api/admin/api-keys?tenantId=xxx
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "列出 API Key", description = "查询租户下的所有 API Key")
    public Result<List<ApiKeyService.ApiKeyVO>> list(
            @Parameter(description = "租户ID") @RequestParam String tenantId) {
        List<ApiKeyService.ApiKeyVO> list = apiKeyService.listApiKeys(tenantId);
        return Result.success(list);
    }

    // ==================== DTO ====================

    @Data
    public static class GenerateApiKeyDTO {
        @NotBlank(message = "租户ID不能为空")
        @Size(max = 64, message = "租户ID长度不能超过64")
        private String tenantId;

        @NotBlank(message = "名称不能为空")
        @Size(max = 100, message = "名称长度不能超过100")
        private String name;

        private List<String> scopes;
    }
}
