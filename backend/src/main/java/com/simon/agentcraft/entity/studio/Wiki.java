package com.simon.agentcraft.entity.studio;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Wiki 主题知识库实体
 * 对应数据表: wiki
 */
@Data
@TableName("wiki")
public class Wiki {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** Wiki 唯一标识 */
    private String wikiKey;

    /** Wiki 名称 */
    private String name;

    /** 描述 */
    private String description;

    /** 封面图 URL */
    private String coverUrl;

    /** 标签列表（JSON 数组） */
    private String tags;

    /** 状态：ACTIVE / ARCHIVED */
    private String status;

    /** 创建者用户ID */
    private Long userId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
