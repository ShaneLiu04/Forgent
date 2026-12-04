package com.simon.agentcraft.techblog.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.simon.agentcraft.techblog.entity.TechBlogSource;

import java.util.List;

/**
 * 厂商来源服务
 */
public interface TechBlogSourceService extends IService<TechBlogSource> {

    /**
     * 根据名称查询来源
     */
    TechBlogSource getByName(String name);

    /**
     * 查询所有启用的来源
     */
    List<TechBlogSource> listActiveSources();
}
