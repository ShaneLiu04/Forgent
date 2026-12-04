package com.simon.agentcraft.techblog.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.common.utils.JwtUtils;
import com.simon.agentcraft.techblog.config.TechBlogProperties;
import com.simon.agentcraft.techblog.crawl.TechBlogCrawlService;
import com.simon.agentcraft.techblog.entity.TechBlogArticle;
import com.simon.agentcraft.techblog.entity.TechBlogReadingProgress;
import com.simon.agentcraft.techblog.entity.TechBlogSiteExport;
import com.simon.agentcraft.techblog.entity.dto.*;
import com.simon.agentcraft.techblog.entity.vo.*;
import com.simon.agentcraft.techblog.service.TechBlogArticleService;
import com.simon.agentcraft.techblog.service.TechBlogReadingProgressService;
import com.simon.agentcraft.techblog.service.TechBlogSiteExportService;
import com.simon.agentcraft.techblog.service.TechBlogSourceService;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * TechBlogHub REST API
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/tech-blog")
@RequiredArgsConstructor
public class TechBlogController {

    private final TechBlogCrawlService crawlService;
    private final TechBlogArticleService articleService;
    private final TechBlogSourceService sourceService;
    private final TechBlogReadingProgressService readingProgressService;
    private final TechBlogSiteExportService siteExportService;
    private final com.simon.agentcraft.service.knowledge.MinioService minioService;
    private final com.simon.agentcraft.techblog.tool.StaticSiteGeneratorTool staticSiteGeneratorTool;
    private final TechBlogProperties techBlogProperties;
    private final JwtUtils jwtUtils;
    private final AsyncTaskExecutor techBlogTaskExecutor;

    private final Map<String, SseEmitter> emitters = new ConcurrentHashMap<>();

    /**
     * 触发抓取任务
     */
    @PostMapping("/crawl")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<CrawlTaskVO> crawl(@Valid @RequestBody CrawlRequestDTO dto,
                                      @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
        Long userId = extractUserId(authHeader);
        String taskId = "techblog-" + System.currentTimeMillis() + "-" + UUID.randomUUID().toString().substring(0, 6);
        SseEmitter emitter = new SseEmitter(Duration.ofMinutes(30).toMillis());
        emitters.computeIfAbsent(taskId, k -> {
            emitter.onCompletion(() -> emitters.remove(k));
            emitter.onTimeout(() -> emitters.remove(k));
            emitter.onError(e -> emitters.remove(k));
            return emitter;
        });

        crawlService.executeCrawlTask(taskId, userId, dto.getSources(), dto.getMaxArticles(),
                dto.getSince(), dto.getUntil(), Boolean.TRUE.equals(dto.getAutoTranslate()), emitter);

        CrawlTaskVO vo = new CrawlTaskVO();
        vo.setTaskId(taskId);
        vo.setStatus("planned");
        vo.setEstimatedDurationSeconds(dto.getMaxArticles() * 120);
        return Result.success(vo);
    }

    /**
     * SSE 进度流
     */
    @GetMapping("/crawl/{taskId}/stream")
    @PreAuthorize("hasRole('ADMIN')")
    public SseEmitter stream(@PathVariable String taskId) {
        SseEmitter emitter = emitters.get(taskId);
        if (emitter == null) {
            SseEmitter empty = new SseEmitter(0L);
            try {
                empty.send(SseEmitter.event().name("done").data("{\"status\":\"not_found\"}"));
                empty.complete();
            } catch (IOException e) {
                log.warn("SSE 发送失败");
            }
            return empty;
        }
        return emitter;
    }

    /**
     * 文章列表
     */
    @GetMapping("/articles")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<com.simon.agentcraft.entity.vo.PageVO<ArticleVO>> list(
            @RequestParam(required = false) Long sourceId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String since,
            @RequestParam(required = false) String until,
            @RequestParam(required = false) List<String> tags,
            @RequestParam(required = false, defaultValue = "publishDate") String sortField,
            @RequestParam(required = false, defaultValue = "desc") String sortOrder,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {

        ArticleQueryDTO query = new ArticleQueryDTO();
        query.setSourceId(sourceId);
        query.setStatus(status);
        query.setKeyword(keyword);
        query.setSince(StringUtils.isNotBlank(since) ? LocalDate.parse(since) : null);
        query.setUntil(StringUtils.isNotBlank(until) ? LocalDate.parse(until) : null);
        query.setTags(tags);
        query.setSortField(sortField);
        query.setSortOrder(sortOrder);

        IPage<TechBlogArticle> result = articleService.pageArticles(new Page<>(page, size), query);
        Long userId = extractUserId(authHeader);
        List<ArticleVO> records = result.getRecords().stream()
                .map(a -> convertToArticleVO(a, userId))
                .collect(Collectors.toList());
        return Result.success(com.simon.agentcraft.entity.vo.PageVO.of(new Page<ArticleVO>(result.getCurrent(), result.getSize())
                .setRecords(records).setTotal(result.getTotal())));
    }

    /**
     * 文章详情
     */
    @GetMapping("/articles/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<ArticleDetailVO> detail(@PathVariable Long id,
                                          @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
        TechBlogArticle article = articleService.getById(id);
        if (article == null) {
            return Result.error("文章不存在");
        }
        Long userId = extractUserId(authHeader);
        ArticleDetailVO vo = convertToDetailVO(article, userId);
        return Result.success(vo);
    }

    /**
     * 更新阅读进度
     */
    @PostMapping("/articles/{id}/read")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Void> updateReadProgress(@PathVariable Long id,
                                           @Valid @RequestBody ReadingProgressDTO dto,
                                           @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
        Long userId = extractUserId(authHeader);
        readingProgressService.saveOrUpdate(userId, id,
                Boolean.TRUE.equals(dto.getIsRead()),
                dto.getProgressPercent(),
                dto.getLastPosition());
        return Result.success(null);
    }

    /**
     * 生成离线站点
     */
    @PostMapping("/export")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<ExportTaskVO> export(@Valid @RequestBody ExportRequestDTO dto,
                                       @RequestHeader(HttpHeaders.AUTHORIZATION) String authHeader) {
        Long userId = extractUserId(authHeader);
        TechBlogSiteExport export = new TechBlogSiteExport();
        export.setUserId(userId);
        export.setExportName(dto.getName());
        export.setFilters(com.alibaba.fastjson2.JSON.toJSONString(dto));
        siteExportService.save(export);

        // 异步生成（使用线程池，避免裸线程）
        Long exportId = export.getId();
        techBlogTaskExecutor.submit(() -> {
            try {
                staticSiteGeneratorTool.generate(exportId, com.alibaba.fastjson2.JSON.toJSONString(dto));
            } catch (Exception e) {
                log.error("导出失败", e);
                siteExportService.markFailed(exportId, e.getMessage());
            }
        });

        ExportTaskVO vo = new ExportTaskVO();
        vo.setExportId(export.getId().toString());
        vo.setStatus("processing");
        vo.setEstimatedSeconds(120);
        return Result.success(vo);
    }

    /**
     * 下载离线站点
     */
    @GetMapping("/export/{exportId}/download")
    @PreAuthorize("hasRole('ADMIN')")
    public void download(@PathVariable Long exportId, HttpServletResponse response) throws IOException {
        TechBlogSiteExport export = siteExportService.getById(exportId);
        if (export == null || !"completed".equals(export.getStatus()) || StringUtils.isBlank(export.getExportPath())) {
            response.sendError(404, "导出文件不存在或未生成完成");
            return;
        }
        siteExportService.incrementDownloadCount(exportId);
        String url = minioService.getPresignedDownloadUrl(techBlogProperties.getMinio().getBucket(), export.getExportPath(), 7);
        response.sendRedirect(url);
    }

    /**
     * 标签统计
     */
    @GetMapping("/stats/tags")
    @PreAuthorize("hasRole('ADMIN')")
    public Result<Map<String, Object>> tagStats(@RequestParam(required = false) Long sourceId) {
        List<TechBlogArticle> articles = articleService.list();
        Map<String, Integer> counts = new HashMap<>();
        int total = 0;
        for (TechBlogArticle article : articles) {
            if (sourceId != null && !sourceId.equals(article.getSourceId())) continue;
            List<String> tags = parseTags(article.getTags());
            for (String tag : tags) {
                counts.merge(tag, 1, Integer::sum);
                total++;
            }
        }
        int finalTotal = total;
        List<TagStatsVO> list = counts.entrySet().stream()
                .map(e -> {
                    TagStatsVO vo = new TagStatsVO();
                    vo.setTag(e.getKey());
                    vo.setCount(e.getValue());
                    vo.setPercentage(finalTotal > 0 ? java.math.BigDecimal.valueOf(e.getValue() * 100.0 / finalTotal).setScale(1, java.math.RoundingMode.HALF_UP) : java.math.BigDecimal.ZERO);
                    return vo;
                })
                .sorted((a, b) -> b.getCount().compareTo(a.getCount()))
                .collect(Collectors.toList());
        Map<String, Object> result = new HashMap<>();
        result.put("totalArticles", articles.size());
        result.put("tagDistribution", list);
        return Result.success(result);
    }

    private Long extractUserId(String authHeader) {
        if (StringUtils.isBlank(authHeader) || !authHeader.startsWith("Bearer ")) {
            return null;
        }
        String token = authHeader.substring(7);
        return jwtUtils.getUserId(token);
    }

    private ArticleVO convertToArticleVO(TechBlogArticle article, Long userId) {
        ArticleVO vo = new ArticleVO();
        vo.setId(article.getId());
        com.simon.agentcraft.techblog.entity.TechBlogSource source = sourceService.getById(article.getSourceId());
        vo.setSource(source != null ? source.getName() : "");
        vo.setSourceDisplayName(source != null ? source.getDisplayName() : "");
        vo.setTitleZh(article.getTitleZh());
        vo.setTitleEn(article.getTitleEn());
        vo.setAuthor(article.getAuthor());
        vo.setPublishDate(article.getPublishDate());
        vo.setSummaryZh(article.getSummaryZh());
        vo.setReadingTimeMinutes(article.getReadingTimeMinutes());
        vo.setTags(parseTags(article.getTags()));
        vo.setVectorId(article.getVectorId());
        vo.setStatus(article.getStatus());
        if (userId != null) {
            TechBlogReadingProgress progress = readingProgressService.getByUserAndArticle(userId, article.getId());
            vo.setIsRead(progress != null && Integer.valueOf(1).equals(progress.getIsRead()));
        }
        return vo;
    }

    private ArticleDetailVO convertToDetailVO(TechBlogArticle article, Long userId) {
        ArticleDetailVO vo = new ArticleDetailVO();
        vo.setId(article.getId());
        com.simon.agentcraft.techblog.entity.TechBlogSource source = sourceService.getById(article.getSourceId());
        vo.setSource(source != null ? source.getName() : "");
        vo.setSourceDisplayName(source != null ? source.getDisplayName() : "");
        vo.setOriginalUrl(article.getOriginalUrl());
        vo.setTitleZh(article.getTitleZh());
        vo.setTitleEn(article.getTitleEn());
        vo.setAuthor(article.getAuthor());
        vo.setPublishDate(article.getPublishDate());
        vo.setContentZh(article.getContentZh());
        vo.setContentEn(article.getContentEn());
        vo.setSummaryZh(article.getSummaryZh());
        vo.setReadingTimeMinutes(article.getReadingTimeMinutes());
        vo.setTags(parseTags(article.getTags()));
        vo.setStatus(article.getStatus());
        vo.setCreatedAt(article.getCreateTime());
        if (userId != null) {
            TechBlogReadingProgress progress = readingProgressService.getByUserAndArticle(userId, article.getId());
            if (progress != null) {
                ReadingProgressVO rvo = new ReadingProgressVO();
                rvo.setIsRead(Integer.valueOf(1).equals(progress.getIsRead()));
                rvo.setProgressPercent(progress.getReadProgressPercent());
                rvo.setLastPosition(progress.getLastReadPosition());
                rvo.setLastReadAt(progress.getLastReadAt());
                vo.setReadingProgress(rvo);
            }
        }
        return vo;
    }

    private List<String> parseTags(String tagsJson) {
        if (StringUtils.isBlank(tagsJson)) return new ArrayList<>();
        try {
            return com.alibaba.fastjson2.JSON.parseArray(tagsJson, String.class);
        } catch (Exception e) {
            return new ArrayList<>();
        }
    }
}
