package com.simon.agentcraft.techblog.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.simon.agentcraft.techblog.entity.TechBlogSiteExport;
import org.apache.ibatis.annotations.Mapper;

/**
 * 离线站点导出记录 Mapper
 */
@Mapper
public interface TechBlogSiteExportMapper extends BaseMapper<TechBlogSiteExport> {
}
