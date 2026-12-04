package com.simon.agentcraft.plugin;

import com.simon.agentcraft.common.result.Result;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;

import java.util.List;
import java.util.Map;

/**
 * 插件管理控制器（管理员）
 * <p>提供插件上传、卸载、查询与执行接口。</p>
 */
@Slf4j
@RestController
@RequestMapping("/api/admin/plugins")
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "agentcraft.plugin", name = "enabled", havingValue = "true")
@Tag(name = "插件管理", description = "插件上传、卸载、查询与执行")
@SecurityRequirement(name = "bearerAuth")
public class PluginController {

    private final PluginManager pluginManager;
    private final PluginRegistry pluginRegistry;

    /**
     * 上传插件 JAR
     * POST /api/admin/plugins/upload
     */
    @PostMapping("/upload")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "上传插件 JAR", description = "上传并动态加载插件 JAR 文件")
    public Result<String> upload(@RequestParam("file") MultipartFile file) {
        try {
            String pluginName = pluginManager.installUploadedJar(file);
            log.info("[PluginController] 插件上传并加载成功: pluginName={}", pluginName);
            return Result.success("插件加载成功", pluginName);
        } catch (IllegalArgumentException | SecurityException e) {
            return Result.error("插件上传被拒绝: " + e.getMessage());
        } catch (Exception e) {
            log.error("[PluginController] 插件上传失败", e);
            return Result.error("插件上传失败，请查看服务端日志");
        }
    }

    /**
     * 卸载插件
     * DELETE /api/admin/plugins/{name}
     */
    @DeleteMapping("/{name}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "卸载插件", description = "卸载指定名称的插件")
    public Result<Void> unload(@Parameter(description = "插件名称") @PathVariable String name) {
        pluginManager.unloadPlugin(name);
        log.info("[PluginController] 插件卸载: name={}", name);
        return Result.success();
    }

    /**
     * 列出所有插件
     * GET /api/admin/plugins
     */
    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "列出插件", description = "查询所有已加载的插件及其状态")
    public Result<List<PluginMetadata>> list() {
        List<PluginMetadata> plugins = pluginManager.listPlugins();
        return Result.success(plugins);
    }

    /**
     * 执行插件
     * POST /api/admin/plugins/{name}/execute
     */
    @PostMapping("/{name}/execute")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "执行插件", description = "手动触发插件执行并传入上下文")
    public Result<Object> execute(@Parameter(description = "插件名称") @PathVariable String name,
                                  @RequestBody Map<String, Object> context) {
        try {
            Object result = pluginManager.executePlugin(name, context);
            return Result.success(result);
        } catch (Exception e) {
            log.error("[PluginController] 插件执行失败: name={}, error={}", name, e.getMessage());
            return Result.error("插件执行失败: " + e.getMessage());
        }
    }
}
