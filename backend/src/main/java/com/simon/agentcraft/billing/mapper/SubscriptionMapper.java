package com.simon.agentcraft.billing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.billing.entity.Subscription;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 订阅 Mapper
 */
@Mapper
public interface SubscriptionMapper extends BaseMapper<Subscription> {

    /**
     * 查询用户当前有效的订阅
     */
    @Select("SELECT * FROM subscription WHERE user_id = #{userId} AND status = 'ACTIVE' AND end_date >= CURDATE() ORDER BY id DESC LIMIT 1")
    Subscription selectActiveByUserId(@Param("userId") Long userId);

    /**
     * 查询租户下所有订阅
     */
    @Select("SELECT * FROM subscription WHERE tenant_id = #{tenantId} ORDER BY id DESC")
    List<Subscription> selectByTenantId(@Param("tenantId") String tenantId);

    /**
     * 查询租户下有效订阅数量（用于统计座位数）
     */
    @Select("SELECT COUNT(*) FROM subscription WHERE tenant_id = #{tenantId} AND status = 'ACTIVE'")
    Long countActiveByTenantId(@Param("tenantId") String tenantId);
}
