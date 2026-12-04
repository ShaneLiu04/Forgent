package com.simon.agentcraft.techblog.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import com.simon.agentcraft.techblog.entity.dto.ArticleQueryDTO;
import com.simon.agentcraft.techblog.mapper.TechBlogArticleMapper;
import com.simon.agentcraft.techblog.service.TechBlogArticleService;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 博客文章服务实现
 */
@Service
public class TechBlogArticleServiceImpl extends ServiceImpl<TechBlogArticleMapper, TechBlogArticle> implements TechBlogArticleService {

    @Override
    public TechBlogArticle getByOriginalUrl(String url) {
        return baseMapper.selectByOriginalUrl(url);
    }

    @Override
    public List<TechBlogArticle> listByCrawlTaskId(String taskId) {
        return baseMapper.selectByCrawlTaskId(taskId);
    }

    @Override
    public IPage<TechBlogArticle> pageArticles(IPage<TechBlogArticle> page, ArticleQueryDTO query) {
        LambdaQueryWrapper<TechBlogArticle> wrapper = new LambdaQueryWrapper<>();
        if (query.getSourceId() != null) {
            wrapper.eq(TechBlogArticle::getSourceId, query.getSourceId());
        }
        if (StringUtils.isNotBlank(query.getStatus())) {
            wrapper.eq(TechBlogArticle::getStatus, query.getStatus());
        }
        if (StringUtils.isNotBlank(query.getKeyword())) {
            wrapper.and(w -> w.like(TechBlogArticle::getTitleZh, query.getKeyword())
                    .or()
                    .like(TechBlogArticle::getTitleEn, query.getKeyword()));
        }
        if (query.getSince() != null) {
            wrapper.ge(TechBlogArticle::getPublishDate, query.getSince());
        }
        if (query.getUntil() != null) {
            wrapper.le(TechBlogArticle::getPublishDate, query.getUntil());
        }
        if (query.getTags() != null && !query.getTags().isEmpty()) {
            wrapper.and(w -> {
                boolean first = true;
                for (String tag : query.getTags()) {
                    if (!org.springframework.util.StringUtils.hasText(tag)) continue;
                    // 使用 LIKE 匹配 JSON 数组中的字符串，兼容 MySQL / H2
                    String pattern = "%\"" + escapeLike(tag) + "\"%";
                    if (first) {
                        w.apply("tags LIKE {0} ESCAPE '!'", pattern);
                        first = false;
                    } else {
                        w.or().apply("tags LIKE {0} ESCAPE '!'", pattern);
                    }
                }
            });
        }
        applySort(wrapper, query.getSortField(), query.getSortOrder());
        return page(page, wrapper);
    }

    private String escapeLike(String value) {
        return value.replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_")
                .replace("[", "![");
    }

    private void applySort(LambdaQueryWrapper<TechBlogArticle> wrapper, String sortField, String sortOrder) {
        boolean asc = "asc".equalsIgnoreCase(sortOrder);
        String field = sortField == null ? "publishDate" : sortField;
        switch (field) {
            case "readingTimeMinutes" -> wrapper.orderBy(true, asc, TechBlogArticle::getReadingTimeMinutes);
            case "createdAt" -> wrapper.orderBy(true, asc, TechBlogArticle::getCreateTime);
            case "titleZh" -> wrapper.orderBy(true, asc, TechBlogArticle::getTitleZh);
            case "publishDate" -> wrapper.orderBy(true, asc, TechBlogArticle::getPublishDate);
            default -> wrapper.orderByDesc(TechBlogArticle::getPublishDate);
        }
    }

    @Override
    public boolean updateStatus(Long articleId, String status, String failReason) {
        TechBlogArticle article = new TechBlogArticle();
        article.setId(articleId);
        article.setStatus(status);
        article.setFailReason(failReason);
        return updateById(article);
    }
}
