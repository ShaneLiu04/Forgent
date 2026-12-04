package com.simon.agentcraft.controller.studio;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.studio.Wiki;
import com.simon.agentcraft.entity.studio.WikiPage;
import com.simon.agentcraft.entity.vo.studio.WikiPageNode;
import com.simon.agentcraft.entity.vo.studio.WikiSummaryVO;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.service.studio.WikiService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * Wiki 接口（仅创建者可访问）
 */
@RestController
@RequestMapping("/api/v2/studio/wikis")
@RequiredArgsConstructor
@Tag(name = "Wiki", description = "层级化组织文档、笔记与产出")
@SecurityRequirement(name = "bearerAuth")
public class WikiController {

    private final WikiService wikiService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "我的 Wiki 列表")
    public Result<List<WikiSummaryVO>> list() {
        return Result.success(wikiService.list(userService.getCurrentUserId()));
    }

    @PostMapping
    @Operation(summary = "创建 Wiki")
    public Result<Wiki> create(@RequestBody Wiki wiki) {
        return Result.success(wikiService.create(wiki, userService.getCurrentUserId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "Wiki 详情")
    public Result<Wiki> get(@PathVariable Long id) {
        return Result.success(wikiService.getOwned(id, userService.getCurrentUserId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新 Wiki")
    public Result<Wiki> update(@PathVariable Long id, @RequestBody Wiki wiki) {
        return Result.success(wikiService.update(id, wiki, userService.getCurrentUserId()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除 Wiki 及其全部页面")
    public Result<Void> delete(@PathVariable Long id) {
        wikiService.delete(id, userService.getCurrentUserId());
        return Result.success();
    }

    @GetMapping("/{id}/tree")
    @Operation(summary = "页面目录树")
    public Result<List<WikiPageNode>> tree(@PathVariable Long id) {
        return Result.success(wikiService.tree(id, userService.getCurrentUserId()));
    }

    @GetMapping("/{id}/pages/{pageId}")
    @Operation(summary = "页面内容（引用页面实时取被引用对象的内容）")
    public Result<WikiPage> page(@PathVariable Long id, @PathVariable Long pageId) {
        return Result.success(wikiService.getPage(id, pageId, userService.getCurrentUserId()));
    }

    @PostMapping("/{id}/pages")
    @Operation(summary = "新建页面")
    public Result<WikiPage> createPage(@PathVariable Long id, @RequestBody WikiPage page) {
        return Result.success(wikiService.createPage(id, page, userService.getCurrentUserId()));
    }

    @PutMapping("/{id}/pages/{pageId}")
    @Operation(summary = "更新页面")
    public Result<WikiPage> updatePage(@PathVariable Long id, @PathVariable Long pageId, @RequestBody WikiPage page) {
        return Result.success(wikiService.updatePage(id, pageId, page, userService.getCurrentUserId()));
    }

    @PostMapping("/{id}/pages/{pageId}/move")
    @Operation(summary = "移动页面")
    public Result<Void> movePage(@PathVariable Long id, @PathVariable Long pageId, @RequestBody MoveRequest request) {
        wikiService.movePage(id, pageId, request.getParentId(), request.getPosition(), userService.getCurrentUserId());
        return Result.success();
    }

    @DeleteMapping("/{id}/pages/{pageId}")
    @Operation(summary = "删除页面及其子页面")
    public Result<Map<String, Integer>> deletePage(@PathVariable Long id, @PathVariable Long pageId) {
        int deleted = wikiService.deletePage(id, pageId, userService.getCurrentUserId());
        return Result.success(Map.of("deleted", deleted));
    }

    @Data
    public static class MoveRequest {
        private Long parentId;
        /** 在同级中的目标位置（从 0 开始），为空则追加到末尾 */
        private Integer position;
    }
}
