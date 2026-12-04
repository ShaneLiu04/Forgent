# 数据访问控制策略
# 禁止未授权用户访问绝密文档
package agentcraft.data_access

import future.keywords.if
import future.keywords.in

# 默认拒绝
default allow := false

# 允许公开数据被任何人访问
allow if {
    input.data_level == "PUBLIC"
}

# 允许已认证用户访问内部数据
allow if {
    input.data_level == "INTERNAL"
    input.user_id > 0
}

# 允许已认证用户访问机密数据（需额外角色校验）
allow if {
    input.data_level == "CONFIDENTIAL"
    input.user_id > 0
    input.action in ["READ", "EXPORT"]
    input.data_region == "cn"
}

# 绝密数据仅允许管理员访问
allow if {
    input.data_level == "TOP_SECRET"
    input.user_id > 0
    input.role == "ADMIN"
    input.action == "READ"
}

# 写入/删除绝密数据需要双重审批标记
allow if {
    input.data_level == "TOP_SECRET"
    input.user_id > 0
    input.role == "ADMIN"
    input.action in ["WRITE", "DELETE"]
    input.approval_count >= 2
}
