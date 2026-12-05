package com.simon.agentcraft.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.simon.agentcraft.common.result.Result;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import com.simon.agentcraft.entity.KbChunk;
import com.simon.agentcraft.entity.KbDocumentVersion;
import com.simon.agentcraft.entity.KbKnowledgeBase;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.mapper.KbChunkMapper;
import com.simon.agentcraft.mapper.KbDocumentVersionMapper;
import com.simon.agentcraft.mapper.KbKnowledgeBaseMapper;
import com.simon.agentcraft.service.KnowledgeBaseService;
import com.simon.agentcraft.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.stream.Collectors;

/**
 * AgentCraft-Claw 知识库管理控制器
 * 提供知识库的分页查询、详情获取、上传、更新和删除等核心操作
 */
@Slf4j
@RestController
@RequestMapping("/api/v2/kb")
@RequiredArgsConstructor
@Tag(name = "知识库", description = "知识库 CRUD、版本管理与分类")
@SecurityRequirement(name = "bearerAuth")
public class KnowledgeBaseController {

    private final KbKnowledgeBaseMapper kbKnowledgeBaseMapper;
    private final KbChunkMapper kbChunkMapper;
    private final KbDocumentVersionMapper versionMapper;
    private final KnowledgeBaseService knowledgeBaseService;
    private final UserService userService;

    // ==================== 查询 ====================

    /**
     * 分页获取知识库列表
     * GET /api/v2/kb/list?page=1&size=10&category=xxx
     */
    @GetMapping("/list")
    @Operation(summary = "分页获取知识库列表", description = "支持按分类筛选")
    public Result<PageVO<KbKnowledgeBase>> list(
            @Parameter(description = "页码") @RequestParam(value = "page", defaultValue = "1") Integer page,
            @Parameter(description = "每页大小") @RequestParam(value = "size", defaultValue = "10") Integer size,
            @Parameter(description = "分类") @RequestParam(value = "category", required = false) String category) {

        Page<KbKnowledgeBase> pageObj = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), 100));
        kbKnowledgeBaseMapper.selectPage(pageObj, new LambdaQueryWrapper<KbKnowledgeBase>()
                .eq(KbKnowledgeBase::getDeleted, 0)
                .eq(StringUtils.isNotBlank(category), KbKnowledgeBase::getCategory, category)
                .orderByDesc(KbKnowledgeBase::getCreateTime));

        return Result.success(PageVO.of(pageObj));
    }

    /**
     * 获取知识库详情（含 chunk_count）
     * GET /api/v2/kb/{id}
     */
    @GetMapping("/{id}")
    @Operation(summary = "获取知识库详情", description = "包含切片数量统计")
    public Result<KbDetailVO> getById(@Parameter(description = "知识库ID") @PathVariable Long id) {
        KbKnowledgeBase kb = kbKnowledgeBaseMapper.selectById(id);
        if (kb == null || (kb.getDeleted() != null && kb.getDeleted() == 1)) {
            return Result.error("知识库不存在");
        }

        // 统计切片数量
        long chunkCount = kbChunkMapper.selectCount(
                new LambdaQueryWrapper<KbChunk>().eq(KbChunk::getKbId, id));

        KbDetailVO vo = new KbDetailVO();
        vo.setId(kb.getId());
        vo.setName(kb.getName());
        vo.setCategory(kb.getCategory());
        vo.setDescription(kb.getDescription());
        vo.setFileUrl(kb.getFileUrl());
        vo.setFileType(kb.getFileType());
        vo.setFileSize(kb.getFileSize());
        vo.setChunkCount((int) chunkCount);
        vo.setCurrentVersionId(kb.getCurrentVersionId());
        vo.setStatus(kb.getStatus());
        vo.setErrorMsg(kb.getErrorMsg());
        vo.setUserId(kb.getUserId());
        vo.setCreateTime(kb.getCreateTime() != null ? kb.getCreateTime().toString() : null);
        vo.setUpdateTime(kb.getUpdateTime() != null ? kb.getUpdateTime().toString() : null);

        return Result.success(vo);
    }

    /**
     * 删除知识库（软删除）
     * DELETE /api/v2/kb/{id}
     */
    /**
     * 重新处理文档（失败重试）
     * POST /api/v2/kb/{id}/reprocess
     */
    @PostMapping("/{id}/reprocess")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "重新处理文档", description = "对失败的知识库文档重新执行解析与向量化")
    public Result<Void> reprocess(@Parameter(description = "知识库ID") @PathVariable Long id) {
        knowledgeBaseService.reprocess(id);
        log.info("[KnowledgeBaseController] 知识库重新处理: id={}", id);
        return Result.success();
    }

    // ==================== 版本管理 ====================

    /**
     * 上传新版本
     * POST /api/v2/kb/{id}/versions
     */
    @PostMapping("/{id}/versions")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "上传新版本", description = "为指定知识库上传新文档版本")
    public Result<Long> uploadVersion(
            @Parameter(description = "知识库ID") @PathVariable Long id,
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "版本标签") @RequestParam(value = "versionLabel", required = false) String versionLabel,
            @Parameter(description = "变更摘要") @RequestParam(value = "changeSummary", required = false) String changeSummary) {
        Long userId = userService.getCurrentUserId();
        Long versionId = knowledgeBaseService.uploadNewVersion(id, file, versionLabel, changeSummary, userId);
        return Result.success("新版本上传成功，正在后台处理...", versionId);
    }

    /**
     * 获取版本列表
     * GET /api/v2/kb/{id}/versions
     */
    @GetMapping("/{id}/versions")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "获取版本列表", description = "查询知识库的所有历史版本")
    public Result<List<KbDocumentVersion>> listVersions(@Parameter(description = "知识库ID") @PathVariable Long id) {
        List<KbDocumentVersion> versions = versionMapper.selectList(
                new LambdaQueryWrapper<KbDocumentVersion>()
                        .eq(KbDocumentVersion::getKbId, id)
                        .orderByDesc(KbDocumentVersion::getVersionNo));
        return Result.success(versions);
    }

    /**
     * 发布指定版本
     * POST /api/v2/kb/{id}/versions/{versionId}/publish
     */
    @PostMapping("/{id}/versions/{versionId}/publish")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "发布版本", description = "将指定版本设为当前生效版本")
    public Result<Void> publishVersion(@Parameter(description = "知识库ID") @PathVariable Long id, @Parameter(description = "版本ID") @PathVariable Long versionId) {
        knowledgeBaseService.publishVersion(id, versionId);
        return Result.success();
    }

    /**
     * 回滚到指定版本
     * POST /api/v2/kb/{id}/versions/{versionId}/rollback
     */
    @PostMapping("/{id}/versions/{versionId}/rollback")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "回滚版本", description = "回滚到指定历史版本")
    public Result<Void> rollbackVersion(@Parameter(description = "知识库ID") @PathVariable Long id, @Parameter(description = "版本ID") @PathVariable Long versionId) {
        knowledgeBaseService.rollbackVersion(id, versionId);
        return Result.success();
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "删除知识库", description = "软删除指定知识库")
    public Result<Void> delete(@Parameter(description = "知识库ID") @PathVariable Long id) {
        KbKnowledgeBase kb = kbKnowledgeBaseMapper.selectById(id);
        if (kb == null || (kb.getDeleted() != null && kb.getDeleted() == 1)) {
            return Result.error("知识库不存在");
        }
        knowledgeBaseService.deleteById(id);
        log.info("[KnowledgeBaseController] 知识库删除完成: id={}", id);
        return Result.success();
    }

    /**
     * 获取所有分类列表
     * GET /api/v2/kb/categories
     */
    @GetMapping("/categories")
    @Operation(summary = "获取分类列表", description = "查询所有知识库分类（去重）")
    public Result<List<String>> categories() {
        List<String> categories = kbKnowledgeBaseMapper.selectList(
                new LambdaQueryWrapper<KbKnowledgeBase>()
                        .eq(KbKnowledgeBase::getDeleted, 0)
                        .select(KbKnowledgeBase::getCategory)
                        .groupBy(KbKnowledgeBase::getCategory)
        ).stream()
                .map(KbKnowledgeBase::getCategory)
                .filter(StringUtils::isNotBlank)
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        return Result.success(categories);
    }

    /**
     * 更新知识库信息
     * PUT /api/v2/kb/{id}
     * body: {name, description, category}
     */
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "更新知识库", description = "更新知识库的名称、描述、分类")
    public Result<Void> update(@Parameter(description = "知识库ID") @PathVariable Long id, @Valid @RequestBody KbUpdateDTO dto) {
        KbKnowledgeBase kb = kbKnowledgeBaseMapper.selectById(id);
        if (kb == null || (kb.getDeleted() != null && kb.getDeleted() == 1)) {
            return Result.error("知识库不存在");
        }

        if (StringUtils.isNotBlank(dto.getName())) {
            kb.setName(dto.getName());
        }
        if (dto.getDescription() != null) {
            kb.setDescription(dto.getDescription());
        }
        if (StringUtils.isNotBlank(dto.getCategory())) {
            kb.setCategory(dto.getCategory());
        }

        kbKnowledgeBaseMapper.updateById(kb);
        log.info("[KnowledgeBaseController] 知识库更新: id={}", id);
        return Result.success();
    }

    // ==================== 上传 ====================

    /**
     * 上传文件并创建知识库
     * POST /api/v2/kb/upload
     * params: file, name, category, description
     */
    @PostMapping("/upload")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "上传文件创建知识库", description = "上传文档并创建知识库，后台异步处理")
    public Result<Long> upload(
            @RequestParam("file") MultipartFile file,
            @Parameter(description = "知识库名称") @RequestParam(value = "name", required = false) String name,
            @Parameter(description = "分类") @RequestParam("category") String category,
            @Parameter(description = "描述") @RequestParam(value = "description", required = false) String description) {

        Long userId = userService.getCurrentUserId();
        String originalName = file.getOriginalFilename();
        String finalName = StringUtils.isNotBlank(name) ? name : originalName;
        Long kbId = knowledgeBaseService.uploadDocument(file, finalName, category, description, userId);

        log.info("[KnowledgeBaseController] 知识库上传: kbId={}, name={}", kbId, finalName);
        return Result.success("上传成功，正在后台处理...", kbId);
    }

    // ==================== VO / DTO ====================

    @Data
    @Schema(name = "KbDetailVO", description = "知识库详情响应")
    public static class KbDetailVO {
        @Schema(description = "知识库ID")
        private Long id;
        @Schema(description = "名称")
        private String name;
        @Schema(description = "分类")
        private String category;
        @Schema(description = "描述")
        private String description;
        @Schema(description = "文件URL")
        private String fileUrl;
        @Schema(description = "文件类型")
        private String fileType;
        @Schema(description = "文件大小(字节)")
        private Long fileSize;
        @Schema(description = "切片数量")
        private Integer chunkCount;
        @Schema(description = "当前版本ID")
        private Long currentVersionId;
        @Schema(description = "状态")
        private String status;
        @Schema(description = "错误信息")
        private String errorMsg;
        @Schema(description = "创建者用户ID")
        private Long userId;
        @Schema(description = "创建时间")
        private String createTime;
        @Schema(description = "更新时间")
        private String updateTime;
    }

    @Data
    @Schema(name = "KbUpdateDTO", description = "知识库更新请求")
    public static class KbUpdateDTO {
        @Schema(description = "知识库名称")
        @Size(max = 200, message = "知识库名称长度不能超过 200")
        private String name;

        @Schema(description = "知识库描述")
        @Size(max = 1000, message = "知识库描述长度不能超过 1000")
        private String description;

        @Schema(description = "知识库分类")
        @Size(max = 50, message = "知识库分类长度不能超过 50")
        private String category;
    }
}
