package com.simon.agentcraft.service.studio;

import com.simon.agentcraft.common.exception.BusinessException;
import com.simon.agentcraft.common.result.ResultCode;

import java.util.Objects;

/**
 * Studio 资源的归属校验。
 *
 * <p>资源不存在与无权访问统一返回 404，避免通过 ID 枚举探测他人资源。</p>
 */
public final class StudioAccess {

    private StudioAccess() {
    }

    public static <T> T requireOwned(T entity, Long ownerId, Long currentUserId) {
        if (entity == null || currentUserId == null || !Objects.equals(ownerId, currentUserId)) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        return entity;
    }

    public static <T> T requireFound(T entity) {
        if (entity == null) {
            throw new BusinessException(ResultCode.NOT_FOUND);
        }
        return entity;
    }
}
