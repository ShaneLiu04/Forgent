package com.simon.agentcraft.controller.studio;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.entity.studio.Note;
import com.simon.agentcraft.entity.vo.PageVO;
import com.simon.agentcraft.entity.vo.studio.NoteDetailVO;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.service.studio.NoteService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 笔记接口（仅创建者可访问）
 */
@RestController
@RequestMapping("/api/v2/studio/notes")
@RequiredArgsConstructor
@Tag(name = "Notes", description = "Markdown 笔记、标签与双向链接")
@SecurityRequirement(name = "bearerAuth")
public class NoteController {

    private final NoteService noteService;
    private final UserService userService;

    @GetMapping
    @Operation(summary = "分页查询笔记（列表不含正文）")
    public Result<PageVO<Note>> list(
            @Parameter(description = "标题/正文关键词") @RequestParam(value = "keyword", required = false) String keyword,
            @Parameter(description = "标签") @RequestParam(value = "tag", required = false) String tag,
            @Parameter(description = "ACTIVE / ARCHIVED") @RequestParam(value = "status", required = false) String status,
            @RequestParam(value = "page", defaultValue = "1") Integer page,
            @RequestParam(value = "size", defaultValue = "50") Integer size) {
        return Result.success(noteService.page(userService.getCurrentUserId(), keyword, tag, status, page, size));
    }

    @GetMapping("/tags")
    @Operation(summary = "标签及使用次数")
    public Result<List<Map<String, Object>>> tags() {
        return Result.success(noteService.tags(userService.getCurrentUserId()));
    }

    @GetMapping("/{id}")
    @Operation(summary = "笔记详情（含出链与反向链接）")
    public Result<NoteDetailVO> detail(@PathVariable Long id) {
        return Result.success(noteService.detail(id, userService.getCurrentUserId()));
    }

    @PostMapping
    @Operation(summary = "创建笔记")
    public Result<Note> create(@RequestBody Note note) {
        return Result.success(noteService.create(note, userService.getCurrentUserId()));
    }

    @PutMapping("/{id}")
    @Operation(summary = "更新笔记")
    public Result<Note> update(@PathVariable Long id, @RequestBody Note note) {
        return Result.success(noteService.update(id, note, userService.getCurrentUserId()));
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "删除笔记")
    public Result<Void> delete(@PathVariable Long id) {
        noteService.delete(id, userService.getCurrentUserId());
        return Result.success();
    }

    @PostMapping("/{id}/summarize")
    @Operation(summary = "AI 生成摘要")
    public Result<Note> summarize(@PathVariable Long id) {
        return Result.success(noteService.summarize(id, userService.getCurrentUserId()));
    }
}
