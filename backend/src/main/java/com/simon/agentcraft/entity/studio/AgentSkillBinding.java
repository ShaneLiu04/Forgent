package com.simon.agentcraft.entity.studio;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * Agent 与 Skill 绑定关系实体
 * 对应数据表: agent_skill_binding
 */
@Data
@TableName("agent_skill_binding")
public class AgentSkillBinding {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long agentId;

    private Long skillId;

    private LocalDateTime createTime;
}
