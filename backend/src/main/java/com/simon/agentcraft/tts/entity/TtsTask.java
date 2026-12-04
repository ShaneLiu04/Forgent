package com.simon.agentcraft.tts.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.FieldFill;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * TTS 合成任务实体
 */
@Data
@TableName("tts_task")
public class TtsTask {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 任务唯一标识（MD5(text+voice)）
     */
    private String taskId;

    /**
     * 原始文本
     */
    private String text;

    /**
     * 语音 ID
     */
    private String voice;

    /**
     * 语速
     */
    private Double speed;

    /**
     * 输出格式
     */
    private String format;

    /**
     * 引擎类型
     */
    private String engine;

    /**
     * 音频文件 URL（MinIO 存储）
     */
    private String audioUrl;

    /**
     * 音频文件大小（字节）
     */
    private Long audioSize;

    /**
     * 音频时长（秒）
     */
    private Integer durationSeconds;

    /**
     * 状态：pending / processing / completed / failed
     */
    private String status;

    /**
     * 失败原因
     */
    private String failReason;

    /**
     * 创建者用户 ID
     */
    private Long userId;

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
     * 缓存命中次数
     */
    private Integer cacheHitCount;

    public TtsTask() {
        this.status = "pending";
        this.cacheHitCount = 0;
    }
}
