package com.simon.agentcraft.techblog.tool;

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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * MCP Tool：技术博客翻译
 *
 * <p>按段落分片翻译，保护代码块与数学公式不被破坏。</p>
 */
@Slf4j
@Component
public class TranslationTool {

    public static final String TOOL_NAME = "tech_blog_translate";

    private static final Pattern CODE_BLOCK = Pattern.compile("(```[\\s\\S]*?```|`[^`\n]+`)");
    private static final Pattern MATH_BLOCK = Pattern.compile("(\\$\\$[\\s\\S]*?\\$\\$|\\$[^$\n]+\\$)");

    private final AiConfigHolder aiConfigHolder;

    public TranslationTool(@Lazy AiConfigHolder aiConfigHolder) {
        this.aiConfigHolder = aiConfigHolder;
    }

    /**
     * 将英文 Markdown 翻译为中文
     *
     * @param content 英文 Markdown 正文
     * @return 中文 Markdown 正文
     */
    @Tool(description = "技术博客翻译：将英文 Markdown 翻译为中文，保留术语、代码块和公式")
    public String translate(
            @ToolParam(description = "英文 Markdown 正文") String content) {
        if (!org.springframework.util.StringUtils.hasText(content)) {
            return "";
        }

        List<Fragment> fragments = split(content);
        StringBuilder result = new StringBuilder();
        ChatModel model = aiConfigHolder.getChatModel();

        for (Fragment fragment : fragments) {
            if (fragment.isProtected) {
                result.append(fragment.text);
            } else {
                String translated = translateFragment(model, fragment.text);
                result.append(translated);
            }
        }
        return result.toString().trim();
    }

    private List<Fragment> split(String content) {
        List<Fragment> fragments = new ArrayList<>();
        StringBuilder protectedMask = new StringBuilder();
        int len = content.length();
        for (int i = 0; i < len; i++) {
            protectedMask.append(' ');
        }

        mask(protectedMask, content, CODE_BLOCK);
        mask(protectedMask, content, MATH_BLOCK);

        StringBuilder current = new StringBuilder();
        boolean currentProtected = false;
        for (int i = 0; i < len; i++) {
            boolean isProtected = protectedMask.charAt(i) == 'X';
            if (i == 0) {
                currentProtected = isProtected;
            }
            if (isProtected != currentProtected && current.length() > 0) {
                fragments.add(new Fragment(current.toString(), currentProtected));
                current = new StringBuilder();
                currentProtected = isProtected;
            }
            current.append(content.charAt(i));
        }
        if (current.length() > 0) {
            fragments.add(new Fragment(current.toString(), currentProtected));
        }
        return fragments;
    }

    private void mask(StringBuilder mask, String content, Pattern pattern) {
        Matcher matcher = pattern.matcher(content);
        while (matcher.find()) {
            for (int i = matcher.start(); i < matcher.end(); i++) {
                mask.setCharAt(i, 'X');
            }
        }
    }

    private String translateFragment(ChatModel model, String text) {
        if (!org.springframework.util.StringUtils.hasText(text.trim())) {
            return text;
        }
        String promptText = PromptLoader.load("tech-blog-translation.txt", Map.of("content", text));
        try {
            return model.call(new Prompt(new UserMessage(promptText)))
                    .getResult()
                    .getOutput()
                    .getText();
        } catch (Exception e) {
            log.warn("[TranslationTool] 段落翻译失败，保留原文: {}", e.getMessage());
            return text;
        }
    }

    private record Fragment(String text, boolean isProtected) {
    }
}
