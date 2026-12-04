package com.simon.agentcraft.abtest.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * A/B 实验埋点事件实体
 * 对应数据表: ab_experiment_event
 *
 * <p>设计要点：
 * 1. 每个请求在命中实验后写入 impression 事件，value 记录响应时间毫秒值。
 * 2. 当回答命中兜底（fallback）时额外写入 fallback 事件，value 固定为 1。
 * 3. 用户提交反馈时写入 feedback 事件，value 记录 rating（1/-1）。
 * 4. user_id / session_id 支持按用户维度聚合指标，也支持匿名会话维度。
 * 5. 事件表按 create_time 建索引，便于后续按时间窗口清洗、聚合。
 */
@Data
@TableName("ab_experiment_event")
public class AbExperimentEvent {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属实验ID */
    private Long experimentId;

    /** 命中的 variant ID */
    private Long variantId;

    /** 用户ID */
    private Long userId;

    /** 会话ID */
    private String sessionId;

    /** 事件类型: impression / response_time / feedback / fallback */
    private String eventType;

    /** 事件数值：响应时间毫秒、feedback rating、fallback 标记等 */
    @com.baomidou.mybatisplus.annotation.TableField("event_value")
    private Double value;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;
}
