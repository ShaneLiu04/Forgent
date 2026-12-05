package com.simon.agentcraft.openapi;

import cn.hutool.crypto.digest.DigestUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.simon.agentcraft.common.result.Result;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;
import org.springframework.util.CollectionUtils;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * API Key 管理服务
 * <p>提供生成、撤销、验证与列表查询能力。Key 明文仅展示一次，数据库仅存储哈希。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agentcraft.api-key", name = "enabled", havingValue = "true")
public class ApiKeyService {

    private final ApiKeyMapper apiKeyMapper;

    /**
     * 生成 API Key
     *
     * @param tenantId 租户ID
     * @param userId   创建者用户ID
     * @param name     Key 名称
     * @param scopes   权限范围列表
     * @return 包含明文 key 的响应（明文仅返回一次）
     */
    public ApiKeyGenerateResult generateApiKey(String tenantId, Long userId, String name, List<String> scopes) {
        String rawKey = "ac_" + UUID.randomUUID().toString().replace("-", "").substring(0, 32);
        String keyHash = DigestUtil.sha256Hex(rawKey);
        String keyPrefix = rawKey.substring(0, 10) + "...";

        ApiKey entity = new ApiKey();
        entity.setTenantId(tenantId);
        entity.setUserId(userId);
        entity.setApiKeyHash(keyHash);
        entity.setApiKeyPrefix(keyPrefix);
        entity.setName(name);
        entity.setScopes(scopes != null ? scopes.toString() : "[]");
        entity.setStatus("ACTIVE");
        entity.setLastUsedAt(null);
        entity.setExpiresAt(null);

        apiKeyMapper.insert(entity);
        log.info("[ApiKeyService] 生成 API Key: tenantId={}, userId={}, name={}", tenantId, userId, name);

        return new ApiKeyGenerateResult(entity.getId(), rawKey, keyPrefix, name, scopes, entity.getCreateTime());
    }

    /**
     * 撤销 API Key
     *
     * @param apiKeyId API Key 数据库ID
     */
    public void revokeApiKey(Long apiKeyId) {
        ApiKey entity = apiKeyMapper.selectById(apiKeyId);
        if (entity == null) {
            throw new IllegalArgumentException("API Key 不存在");
        }
        entity.setStatus("REVOKED");
        apiKeyMapper.updateById(entity);
        log.info("[ApiKeyService] 撤销 API Key: id={}", apiKeyId);
    }

    /**
     * 验证 API Key 有效性
     *
     * @param rawKey 明文 API Key
     * @return 有效的 ApiKey 实体，无效时返回 null
     */
    public ApiKey validateApiKey(String rawKey) {
        if (!StringUtils.hasText(rawKey) || !rawKey.startsWith("ac_")) {
            return null;
        }
        String keyHash = DigestUtil.sha256Hex(rawKey);

        ApiKey entity = apiKeyMapper.selectOne(
                Wrappers.<ApiKey>lambdaQuery()
                        .eq(ApiKey::getApiKeyHash, keyHash)
                        .eq(ApiKey::getStatus, "ACTIVE")
                        .eq(ApiKey::getDeleted, 0));

        if (entity == null) {
            return null;
        }

        // 检查过期
        if (entity.getExpiresAt() != null && entity.getExpiresAt().isBefore(LocalDateTime.now())) {
            entity.setStatus("EXPIRED");
            apiKeyMapper.updateById(entity);
            log.warn("[ApiKeyService] API Key 已过期: id={}", entity.getId());
            return null;
        }

        return entity;
    }

    /**
     * 列出租户下的所有 API Key
     *
     * @param tenantId 租户ID
     * @return API Key 列表
     */
    public List<ApiKeyVO> listApiKeys(String tenantId) {
        List<ApiKey> list = apiKeyMapper.selectList(
                Wrappers.<ApiKey>lambdaQuery()
                        .eq(ApiKey::getTenantId, tenantId)
                        .eq(ApiKey::getDeleted, 0)
                        .orderByDesc(ApiKey::getCreateTime));

        return list.stream().map(this::toVo).collect(Collectors.toList());
    }

    /**
     * 更新最后使用时间
     *
     * @param id API Key ID
     */
    public void updateLastUsed(Long id) {
        ApiKey entity = new ApiKey();
        entity.setId(id);
        entity.setLastUsedAt(LocalDateTime.now());
        apiKeyMapper.updateById(entity);
    }

    private ApiKeyVO toVo(ApiKey entity) {
        ApiKeyVO vo = new ApiKeyVO();
        vo.setId(entity.getId());
        vo.setTenantId(entity.getTenantId());
        vo.setUserId(entity.getUserId());
        vo.setName(entity.getName());
        vo.setPrefix(entity.getApiKeyPrefix());
        vo.setScopes(entity.getScopes());
        vo.setStatus(entity.getStatus());
        vo.setLastUsedAt(entity.getLastUsedAt());
        vo.setExpiresAt(entity.getExpiresAt());
        vo.setCreateTime(entity.getCreateTime());
        return vo;
    }

    // ==================== DTO / VO ====================

    @lombok.Data
    public static class ApiKeyGenerateResult {
        private Long id;
        @lombok.ToString.Exclude
        private String rawKey;
        private String prefix;
        private String name;
        private List<String> scopes;
        private LocalDateTime createTime;

        public ApiKeyGenerateResult(Long id, String rawKey, String prefix, String name, List<String> scopes, LocalDateTime createTime) {
            this.id = id;
            this.rawKey = rawKey;
            this.prefix = prefix;
            this.name = name;
            this.scopes = scopes;
            this.createTime = createTime;
        }
    }

    @lombok.Data
    public static class ApiKeyVO {
        private Long id;
        private String tenantId;
        private Long userId;
        private String name;
        private String prefix;
        private String scopes;
        private String status;
        private LocalDateTime lastUsedAt;
        private LocalDateTime expiresAt;
        private LocalDateTime createTime;
    }
}
