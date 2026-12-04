package com.simon.agentcraft.billing.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.billing.entity.BillingEvent;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 计费事件 Mapper
 */
@Mapper
public interface BillingEventMapper extends BaseMapper<BillingEvent> {

    /**
     * 查询用户在时间段内的总费用
     */
    @Select("SELECT COALESCE(SUM(cost), 0) FROM billing_event WHERE user_id = #{userId} AND status = 'SUCCESS' AND created_at BETWEEN #{start} AND #{end}")
    BigDecimal sumCostByUserIdAndDateRange(@Param("userId") Long userId,
                                             @Param("start") LocalDateTime start,
                                             @Param("end") LocalDateTime end);

    /**
     * 查询租户在时间段内的计费事件
     */
    @Select("SELECT * FROM billing_event WHERE tenant_id = #{tenantId} AND created_at BETWEEN #{start} AND #{end} ORDER BY created_at DESC")
    List<BillingEvent> selectByTenantIdAndDateRange(@Param("tenantId") String tenantId,
                                                     @Param("start") LocalDateTime start,
                                                     @Param("end") LocalDateTime end);

    /**
     * 查询租户在时间段内的总费用
     */
    @Select("SELECT COALESCE(SUM(cost), 0) FROM billing_event WHERE tenant_id = #{tenantId} AND status = 'SUCCESS' AND created_at BETWEEN #{start} AND #{end}")
    BigDecimal sumCostByTenantIdAndDateRange(@Param("tenantId") String tenantId,
                                             @Param("start") LocalDateTime start,
                                             @Param("end") LocalDateTime end);

    /**
     * 查询用户今日已使用 Token 数
     */
    @Select("SELECT COALESCE(SUM(amount), 0) FROM billing_event WHERE user_id = #{userId} AND event_type = 'TOKEN_CHARGE' AND status = 'SUCCESS' AND DATE(created_at) = CURDATE()")
    Long sumTodayTokensByUserId(@Param("userId") Long userId);
}
