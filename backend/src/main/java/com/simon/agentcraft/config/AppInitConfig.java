package com.simon.agentcraft.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.McpToolRegistry;
import com.simon.agentcraft.mapper.McpToolRegistryMapper;
import com.simon.agentcraft.claw.BrowserClaw;
import com.simon.agentcraft.mcp.DocSearchTool;
import com.simon.agentcraft.mcp.KeywordSearchTool;
import com.simon.agentcraft.mcp.MemoryTool;
import com.simon.agentcraft.mcp.WebSearchTool;
import com.simon.agentcraft.service.knowledge.MilvusService;
import com.simon.agentcraft.service.knowledge.MinioService;
import com.simon.agentcraft.techblog.tool.BlogDiscoveryTool;
import com.simon.agentcraft.techblog.tool.ContentFetchTool;
import com.simon.agentcraft.techblog.tool.StaticSiteGeneratorTool;
import com.simon.agentcraft.techblog.tool.SummarizeTool;
import com.simon.agentcraft.techblog.tool.TaggingTool;
import com.simon.agentcraft.techblog.tool.TranslationTool;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 应用启动初始化
 * 自动创建 MinIO Bucket 和 Milvus Collection
 */
@Slf4j
@Component
@Profile("!test")
@RequiredArgsConstructor
public class AppInitConfig implements ApplicationRunner {

    private final MinioService minioService;
    private final MilvusService milvusService;
    private final McpToolRegistryMapper mcpToolRegistryMapper;

    /** 系统内置工具定义：name / description / mode */
    private static final List<Object[]> BUILTIN_TOOLS = List.of(
            new Object[]{DocSearchTool.TOOL_NAME,              "语义向量文档检索：根据语义相似度从知识库中检索最相关的文档切片",        "embedded"},
            new Object[]{KeywordSearchTool.TOOL_NAME,          "关键词BM25文档检索：根据关键词精确匹配从知识库中检索文档切片",         "embedded"},
            new Object[]{WebSearchTool.TOOL_NAME,              "互联网实时检索：调用 Tavily API 获取最新网页信息",                      "remote"},
            new Object[]{MemoryTool.RECALL_TOOL_NAME,          "召回用户长期记忆：从 Working/Semantic/Episodic/Procedural 四层记忆中召回", "embedded"},
            new Object[]{MemoryTool.STORE_TOOL_NAME,           "写入用户长期记忆：将用户明确表达的偏好持久化到 MySQL",                   "embedded"},
            new Object[]{BrowserClaw.TOOL_NAME,                "浏览器自动化：网页浏览、内容提取、联网搜索、截图、点击、填写、滚动",     "remote"},
            new Object[]{BlogDiscoveryTool.TOOL_NAME,          "TechBlogHub 来源发现：通过 RSS/Sitemap/API/Tavily 发现 AI 大厂博客源",   "remote"},
            new Object[]{ContentFetchTool.TOOL_NAME,           "TechBlogHub 内容抓取：抓取文章原文并做可读性提取",                       "remote"},
            new Object[]{SummarizeTool.TOOL_NAME,              "TechBlogHub 摘要生成：为文章生成中文摘要",                               "embedded"},
            new Object[]{TranslationTool.TOOL_NAME,            "TechBlogHub 翻译：将英文文章翻译为中文",                                   "embedded"},
            new Object[]{TaggingTool.TOOL_NAME,                "TechBlogHub 标签：为文章生成结构化标签",                                   "embedded"},
            new Object[]{StaticSiteGeneratorTool.TOOL_NAME,    "TechBlogHub 离线站点导出：生成带 FlexSearch 索引的静态知识库站点",        "remote"}
    );

    @Override
    public void run(ApplicationArguments args) {
        log.info("========== AgentCraft-Claw 系统初始化 ==========");
        minioService.initBucket();
        milvusService.initCollection();
        syncMcpToolRegistry();
        log.info("========== 初始化完成 ==========");
    }

    /**
     * 启动时将内置工具同步到 mcp_tool_registry 表。
     * 已存在的记录不覆盖（保留调用统计），缺失的补充插入。
     */
    private void syncMcpToolRegistry() {
        for (Object[] def : BUILTIN_TOOLS) {
            String name = (String) def[0];
            boolean exists = mcpToolRegistryMapper.selectCount(
                    new LambdaQueryWrapper<McpToolRegistry>()
                            .eq(McpToolRegistry::getName, name)) > 0;
            if (!exists) {
                McpToolRegistry registry = new McpToolRegistry();
                registry.setName(name);
                registry.setDescription((String) def[1]);
                registry.setMode((String) def[2]);
                registry.setCallCount(0L);
                registry.setAvgLatencyMs(0);
                registry.setStatus("active");
                mcpToolRegistryMapper.insert(registry);
                log.info("[McpToolRegistry] 注册内置工具: {}", name);
            }
        }
    }
}
