package com.simon.agentcraft.techblog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.simon.agentcraft.techblog.entity.TechBlogSource;
import com.simon.agentcraft.techblog.mapper.TechBlogSourceMapper;
import com.simon.agentcraft.techblog.service.TechBlogSourceService;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 厂商来源服务实现
 */
@Service
public class TechBlogSourceServiceImpl extends ServiceImpl<TechBlogSourceMapper, TechBlogSource> implements TechBlogSourceService {

    @Override
    public TechBlogSource getByName(String name) {
        LambdaQueryWrapper<TechBlogSource> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TechBlogSource::getName, name);
        return getOne(wrapper);
    }

    @Override
    public List<TechBlogSource> listActiveSources() {
        LambdaQueryWrapper<TechBlogSource> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(TechBlogSource::getIsActive, 1);
        return list(wrapper);
    }
}
