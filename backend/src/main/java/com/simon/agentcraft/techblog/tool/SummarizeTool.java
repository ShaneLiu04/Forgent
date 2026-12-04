package com.simon.agentcraft.techblog.tool;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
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

import java.util.Map;

/**
 * MCP Tool：结构化摘要生成
 */
@Slf4j
@Component
public class SummarizeTool {

    public static final String TOOL_NAME = "tech_blog_summarize";

    private final AiConfigHolder aiConfigHolder;

    public SummarizeTool(@Lazy AiConfigHolder aiConfigHolder) {
        this.aiConfigHolder = aiConfigHolder;
    }

    /**
     * 生成中文结构化摘要
     *
     * @param title   文章标题
     * @param content 中文正文
     * @return 四段式摘要
     */
    @Tool(description = "生成技术博客中文结构化摘要：背景/方法/结论/意义")
    public String summarize(
            @ToolParam(description = "文章标题") String title,
            @ToolParam(description = "中文正文") String content) {
        if (!org.springframework.util.StringUtils.hasText(content)) {
            return "";
        }
        String excerpt = content.length() > 4000 ? content.substring(0, 4000) : content;
        String promptText = PromptLoader.load("tech-blog-summary.txt",
                Map.of("title", StringUtils.defaultString(title), "content", excerpt));
        try {
            ChatModel model = aiConfigHolder.getChatModel();
            String json = model.call(new Prompt(new UserMessage(promptText)))
                    .getResult()
                    .getOutput()
                    .getText();
            JSONObject obj = JSON.parseObject(json);
            if (obj == null) return "";
            return String.format("背景：%s\n方法：%s\n结论：%s\n意义：%s",
                    obj.getString("background"),
                    obj.getString("method"),
                    obj.getString("conclusion"),
                    obj.getString("significance"));
        } catch (Exception e) {
            log.warn("[SummarizeTool] 摘要生成失败: {}", e.getMessage());
            return "";
        }
    }

    /**
     * 计算阅读时长（分钟）
     *
     * @param content 中文 Markdown 正文
     * @return 阅读时长
     */
    @Tool(description = "计算技术博客阅读时长（分钟）")
    public int estimateReadingTime(@ToolParam(description = "中文 Markdown 正文") String content) {
        if (!org.springframework.util.StringUtils.hasText(content)) return 1;
        int chineseChars = 0;
        int codeLines = 0;
        boolean inCodeBlock = false;
        for (String line : content.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("```")) {
                inCodeBlock = !inCodeBlock;
                continue;
            }
            if (inCodeBlock) {
                if (!trimmed.isEmpty()) codeLines++;
            } else {
                for (char c : line.toCharArray()) {
                    if (Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS
                            || Character.UnicodeBlock.of(c) == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS_EXTENSION_A) {
                        chineseChars++;
                    }
                }
            }
        }
        double minutes = chineseChars / 400.0 + codeLines * 0.5;
        return Math.max(1, (int) Math.ceil(minutes));
    }
}
