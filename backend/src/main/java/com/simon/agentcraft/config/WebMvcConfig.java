package com.simon.agentcraft.config;

import com.simon.agentcraft.masking.MaskingInterceptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Paths;

/**
 * 本地静态资源映射：将 /uploads/** 路由到磁盘上的 upload.path 目录
 */
@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    @Value("${upload.path:uploads}")
    private String uploadPath;

    private final MaskingInterceptor maskingInterceptor;

    public WebMvcConfig(MaskingInterceptor maskingInterceptor) {
        this.maskingInterceptor = maskingInterceptor;
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 将 /uploads/** 映射到本地磁盘目录，末尾必须加 /
        String location = "file:" + Paths.get(uploadPath).toAbsolutePath() + "/";
        registry.addResourceHandler("/uploads/**")
                .addResourceLocations(location);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // 注册脱敏拦截器，对所有 API 路径生效（排除静态资源）
        registry.addInterceptor(maskingInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/user/login", "/api/user/register", "/api/user/forgot-password/**", "/api/user/refresh-token");
    }
}
