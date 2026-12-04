# 跨境传输限制策略
# 禁止机密数据跨境传输
package agentcraft.cross_border

import future.keywords.if
import future.keywords.in

# 默认允许（同区域内传输）
default allow := true

# 公开数据允许跨境传输
allow if {
    input.data_level == "PUBLIC"
}

# 内部数据允许跨境传输到特定合规区域
allow if {
    input.data_level == "INTERNAL"
    input.target_region in ["cn", "sg", "eu"]
}

# 机密数据禁止跨境传输（除非目标区域为同国家或已签署 DPA）
allow := false if {
    input.data_level == "CONFIDENTIAL"
    input.source_region != input.target_region
    not input.dpa_signed
}

# 绝密数据绝对禁止跨境传输
allow := false if {
    input.data_level == "TOP_SECRET"
    input.source_region != input.target_region
}

# 绝密数据在同区域内也需额外审批
allow if {
    input.data_level == "TOP_SECRET"
    input.source_region == input.target_region
    input.approval_count >= 2
}
