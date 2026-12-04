package com.simon.agentcraft.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 语义记忆 - 结构化事实与偏好。
 *
 * <p>存储跨 Craft、跨会话的可复用结构化知识，例如用户偏好、业务规则、
 * 从 RAG 结果或 Craft 输出中抽取的事实三元组等。</p>
 */
@Data
@TableName("semantic_memory")
public class SemanticMemory {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 全局唯一记忆ID */
    private String memoryId;

    /** 所属用户，NULL 表示公共知识 */
    private Long userId;

    /** 来源 Craft ID */
    private String craftId;

    /** 关联知识库ID */
    private Long kbId;

    /** 记忆类别：fact / preference / constraint */
    private String category;

    /** 文本内容 */
    private String content;

    /** Milvus 向量ID */
    private String contentVectorId;

    /** 来源：user_explicit / extraction / craft_result */
    private String sourceType;

    /** 置信度/权重 */
    private BigDecimal weight;

    /** 状态：ACTIVE / ARCHIVED */
    private String status;

    /** 逻辑删除 */
    @TableLogic
    private Integer deleted;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;
}
