package com.simon.agentcraft.techblog.tool;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.nio.charset.StandardCharsets;
import java.util.Map;

/**
 * TechBlogHub 提示词加载器
 */
@Slf4j
public final class PromptLoader {

    private PromptLoader() {
    }

    /**
     * 加载 classpath prompts 目录下的提示词文件并替换占位符
     */
    public static String load(String filename, Map<String, String> placeholders) {
        try {
            ClassPathResource resource = new ClassPathResource("prompts/" + filename);
            String template = StreamUtils.copyToString(resource.getInputStream(), StandardCharsets.UTF_8);
            if (placeholders == null) {
                return template;
            }
            for (Map.Entry<String, String> entry : placeholders.entrySet()) {
                template = template.replace("{" + entry.getKey() + "}", entry.getValue() != null ? entry.getValue() : "");
            }
            return template;
        } catch (Exception e) {
            log.error("加载提示词失败: {}", filename, e);
            throw new IllegalStateException("加载提示词失败: " + filename);
        }
    }
}
