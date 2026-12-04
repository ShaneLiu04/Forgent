# 数据保留期限策略
# 数据保留超过 3 年必须归档
package agentcraft.data_retention

import future.keywords.if
import future.keywords.in

# 默认允许（未命中保留规则时不过期）
default allow := true

# 财务数据保留 7 年，超过则必须归档
time_expired if {
    input.data_type == "FINANCIAL"
    input.create_time + (7 * 365 * 24 * 60 * 60 * 1000) < input.now
}

# 审计日志保留 3 年，超过则必须归档
time_expired if {
    input.data_type == "AUDIT_LOG"
    input.create_time + (3 * 365 * 24 * 60 * 60 * 1000) < input.now
}

# 用户会话数据保留 30 天
time_expired if {
    input.data_type == "SESSION"
    input.create_time + (30 * 24 * 60 * 60 * 1000) < input.now
}

# 知识库文档默认保留 5 年
time_expired if {
    input.data_type == "KNOWLEDGE_BASE"
    input.create_time + (5 * 365 * 24 * 60 * 60 * 1000) < input.now
}

# 通用规则：传入 retention_days 时直接按传入值计算
time_expired if {
    input.retention_days > 0
    input.create_time + (input.retention_days * 24 * 60 * 60 * 1000) < input.now
}

# 当数据过期时返回 false（拒绝保留，要求归档）
allow := false if time_expired
