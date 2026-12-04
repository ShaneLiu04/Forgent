package com.simon.agentcraft.entity.studio;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Wiki 页面/目录实体
 * 对应数据表: wiki_page
 */
@Data
@TableName("wiki_page")
public class WikiPage {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 所属 Wiki ID */
    private Long wikiId;

    /** 父页面ID，0为顶层 */
    private Long parentId;

    /** 页面标题 */
    private String title;

    /** 页面内容（Markdown） */
    private String content;

    /** 页面类型：doc/note/link/output */
    private String pageType;

    /** 关联对象ID */
    private Long refId;

    /** 排序 */
    private Integer sortOrder;

    /** 创建者用户ID */
    private Long userId;

    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    @TableLogic
    private Integer deleted;
}
