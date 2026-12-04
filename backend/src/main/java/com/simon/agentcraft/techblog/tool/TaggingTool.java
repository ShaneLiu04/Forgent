package com.simon.agentcraft.techblog.tool;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.simon.agentcraft.config.AiConfigHolder;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * MCP Tool：16 维语义标签分类
 */
@Slf4j
@Component
public class TaggingTool {

    public static final String TOOL_NAME = "tech_blog_tag";

    private static final List<String> VALID_TAGS = List.of(
            "Agent", "推理模型", "MoE", "RAG", "风险对齐", "长上下文", "多模态", "Scaling Law",
            "评估基准", "训练基础设施", "数据工程", "产品应用", "安全隐私", "经济影响",
            "开源生态", "硬件加速"
    );

    private final AiConfigHolder aiConfigHolder;

    public TaggingTool(@Lazy AiConfigHolder aiConfigHolder) {
        this.aiConfigHolder = aiConfigHolder;
    }

    /**
     * 为文章打上语义标签
     *
     * @param title   中文标题
     * @param summary 中文摘要
     * @param excerpt 正文前 1000 字
     * @return 标签数组
     */
    @Tool(description = "技术博客语义标签：从 16 维预定义标签中选择最相关的 1-3 个")
    public List<String> tag(
            @ToolParam(description = "中文标题") String title,
            @ToolParam(description = "中文摘要") String summary,
            @ToolParam(description = "正文前 1000 字") String excerpt) {

        String promptText = PromptLoader.load("tech-blog-tagging.txt", Map.of(
                "title", StringUtils.defaultString(title),
                "summary", StringUtils.defaultString(summary),
                "excerpt", StringUtils.defaultString(excerpt)));

        try {
            ChatModel model = aiConfigHolder.getChatModel();
            String json = model.call(new Prompt(new UserMessage(promptText)))
                    .getResult()
                    .getOutput()
                    .getText();
            JSONArray array = JSON.parseArray(json);
            if (array == null) return List.of();

            List<String> tags = new ArrayList<>();
            for (int i = 0; i < array.size() && i < 3; i++) {
                String tag = array.getString(i);
                if (VALID_TAGS.contains(tag)) {
                    tags.add(tag);
                }
            }
            return tags;
        } catch (Exception e) {
            log.warn("[TaggingTool] 标签生成失败: {}", e.getMessage());
            return List.of();
        }
    }
}
