package com.simon.agentcraft.collab.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldFill;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 协作文档实体 - 用于存储多人协作编辑的知识库文档状态
 * 基于 Yjs CRDT 算法实现无冲突实时协作
 */
@Data
@TableName("collab_document")
public class CollaborativeDocument {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 关联知识库 ID
     */
    private Long kbId;

    /**
     * 文档内容（最新合并后的文本，用于快速读取）
     */
    private String content;

    /**
     * Yjs 二进制状态数据（CRDT 完整状态，用于状态恢复）
     */
    private byte[] yjsState;

    /**
     * 文档版本号（乐观锁）
     */
    private Integer version;

    /**
     * 最后编辑者用户 ID
     */
    private Long lastEditor;

    /**
     * 最后编辑时间
     */
    private LocalDateTime lastEditTime;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 是否启用协作（默认关闭）
     */
    private Boolean enabled;

    /**
     * 当前在线用户数量（非持久化，用于快速统计）
     */
    @TableField(exist = false)
    private Integer onlineUserCount;

    /**
     * 获取文档内容长度（字符数）
     */
    public Integer getContentLength() {
        return content != null ? content.length() : 0;
    }

    /**
     * 获取 Yjs 状态大小（字节）
     */
    public Integer getYjsStateSize() {
        return yjsState != null ? yjsState.length : 0;
    }
}
