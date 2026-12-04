package com.simon.agentcraft.techblog.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * TechBlogHub 配置属性
 */
@Data
@Component
@ConfigurationProperties(prefix = "tech-blog")
public class TechBlogProperties {

    private Minio minio = new Minio();
    private Crawl crawl = new Crawl();
    private Playwright playwright = new Playwright();
    private List<String> urlWhitelist = new ArrayList<>();
    private Reviewer reviewer = new Reviewer();

    @Data
    public static class Minio {
        private String bucket = "tech-blog-sites";
    }

    @Data
    public static class Crawl {
        private int requestIntervalMs = 3000;
        private int maxRetries = 3;
        private List<String> userAgentPool = new ArrayList<>();
    }

    @Data
    public static class Playwright {
        private boolean enabled = false;
        private int timeoutMs = 30000;
        private String waitUntil = "networkidle";
    }

    @Data
    public static class Reviewer {
        private double threshold = 0.85;
        private int maxRetries = 2;
    }
}
