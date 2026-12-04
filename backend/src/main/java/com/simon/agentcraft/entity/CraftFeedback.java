package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Craft 执行反馈
 *
 * <p>记录用户对 Craft 执行结果的评分与评论，用于质量评估与后续优化。</p>
 */
@Data
@TableName("craft_feedback")
public class CraftFeedback {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** Craft ID */
    private String craftId;

    /** 反馈用户 */
    private Long userId;

    /** 评分 1-5 */
    private Integer rating;

    /** 评论 */
    private String comment;

    /** 创建时间 */
    private LocalDateTime createTime;
}
