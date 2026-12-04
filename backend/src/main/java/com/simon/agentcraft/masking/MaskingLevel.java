package com.simon.agentcraft.masking;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 脱敏层级枚举
 * 定义数据脱敏生效的层级范围，支持多层脱敏策略叠加
 */
@Getter
@RequiredArgsConstructor
public enum MaskingLevel {

    /**
     * 数据库层：数据持久化到数据库时进行脱敏
     * 适用于数据库审计、日志表存储等场景
     */
    L1_DB("数据库层"),

    /**
     * 应用层：应用内部数据处理时进行脱敏（API 返回、Service 层处理）
     * 默认层级，通过 Jackson 序列化器自动生效
     */
    L2_API("应用层"),

    /**
     * 日志层：日志输出时进行脱敏
     * 防止敏感信息泄露到日志文件或日志收集系统
     */
    L3_LOG("日志层"),

    /**
     * 前端层：数据到达前端展示时进行脱敏
     * 适用于前端直接渲染的场景
     */
    L4_FRONTEND("前端层");

    private final String description;
}
