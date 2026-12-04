package com.simon.agentcraft.service.rag;

import com.simon.agentcraft.tenant.TenantContext;

import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * RAG 缓存的可见范围：租户 + 用户 + 检索的知识库集合。
 *
 * <p>同一问题在不同用户/不同知识库下答案不同，且答案可能包含私有知识库内容，
 * 因此缓存键必须包含完整范围，否则会把 A 用户的私有资料回放给 B 用户。</p>
 *
 * @param key   参与缓存键计算的范围串
 * @param kbIds 去重排序后的知识库 ID；为空表示“用户可见的全部知识库”
 */
public record RagCacheScope(String key, List<Long> kbIds) {

    /** 未指定知识库时，用于反向索引的占位标识：任何知识库更新都要失效这类缓存 */
    public static final String ALL_KB = "all";

    public static RagCacheScope of(Object userId, List<Long> kbIds) {
        List<Long> normalizedKbIds = kbIds == null ? List.of() : kbIds.stream()
                .filter(Objects::nonNull)
                .distinct()
                .sorted()
                .toList();
        String tenant = TenantContext.getCurrentTenantId();
        String kbPart = normalizedKbIds.isEmpty() ? ALL_KB
                : normalizedKbIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        String key = "t=" + (tenant == null ? "-" : tenant)
                + "|u=" + (userId == null ? "-" : userId)
                + "|kb=" + kbPart;
        return new RagCacheScope(key, normalizedKbIds);
    }

    /** 反向索引维度：具体知识库 ID，或 {@link #ALL_KB} */
    public List<String> indexTags() {
        if (kbIds.isEmpty()) {
            return List.of(ALL_KB);
        }
        return kbIds.stream().map(String::valueOf).toList();
    }
}
