package com.simon.agentcraft.openapi;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * API Key 数据访问层
 * <p>基于 MyBatis-Plus 提供 CRUD 能力。</p>
 */
@Mapper
public interface ApiKeyMapper extends BaseMapper<ApiKey> {
}
