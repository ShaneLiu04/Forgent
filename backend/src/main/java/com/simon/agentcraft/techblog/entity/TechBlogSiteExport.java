package com.simon.agentcraft.techblog.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * TechBlogHub 离线站点导出记录
 */
@Data
@TableName("tech_blog_site_export")
public class TechBlogSiteExport {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long userId;

    private String exportName;

    private String exportPath;

    private Integer articleCount;

    private String filters;

    private Long fileSizeBytes;

    private Integer downloadCount;

    private String status;

    private String failReason;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT)
    private LocalDateTime createTime;

    @TableField(fill = com.baomidou.mybatisplus.annotation.FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;
}
