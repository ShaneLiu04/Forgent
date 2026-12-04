package com.simon.agentcraft.techblog.service.impl;

import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.simon.agentcraft.techblog.entity.TechBlogReadingProgress;
import com.simon.agentcraft.techblog.mapper.TechBlogReadingProgressMapper;
import com.simon.agentcraft.techblog.service.TechBlogReadingProgressService;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 阅读进度服务实现
 */
@Service
public class TechBlogReadingProgressServiceImpl extends ServiceImpl<TechBlogReadingProgressMapper, TechBlogReadingProgress> implements TechBlogReadingProgressService {

    @Override
    public void saveOrUpdate(Long userId, Long articleId, Boolean isRead, Integer progressPercent, String lastPosition) {
        TechBlogReadingProgress progress = baseMapper.selectByUserAndArticle(userId, articleId);
        if (progress == null) {
            progress = new TechBlogReadingProgress();
            progress.setUserId(userId);
            progress.setArticleId(articleId);
        }
        if (isRead != null) {
            progress.setIsRead(isRead ? 1 : 0);
        }
        if (progressPercent != null) {
            progress.setReadProgressPercent(progressPercent);
        }
        if (lastPosition != null) {
            progress.setLastReadPosition(lastPosition);
        }
        progress.setLastReadAt(LocalDateTime.now());
        saveOrUpdate(progress);
    }

    @Override
    public TechBlogReadingProgress getByUserAndArticle(Long userId, Long articleId) {
        return baseMapper.selectByUserAndArticle(userId, articleId);
    }
}
