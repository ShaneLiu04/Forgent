package com.simon.agentcraft.entity.studio;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Skill 能力实体
 * 对应数据表: skill
 */
@Data
@TableName("skill")
public class Skill {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** Skill 唯一标识 */
    private String skillKey;

    /** Skill 名称 */
    private String name;

    /** 描述 */
    private String description;

    /** 分类：reading/review/coding/writing/custom */
    private String category;

    /** 提示词模板 */
    private String promptTemplate;

    /** 示例输入 */
    private String exampleInput;

    /** 示例输出 */
    private String exampleOutput;

    /** 参考知识库 ID 列表（JSON 数组），运行时在这些知识库中检索上下文 */
    private String referenceDocs;

    /** 状态：ACTIVE / DISABLED */
    private String status;

    /** 是否内置：0否 1是 */
    private Integer builtin;

    /** 创建者用户ID（内置为 NULL） */
    private Long userId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
