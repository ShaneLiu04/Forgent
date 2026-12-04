package com.simon.agentcraft.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.entity.studio.WikiPage;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface WikiPageMapper extends BaseMapper<WikiPage> {
}
