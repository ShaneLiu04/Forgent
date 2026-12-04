package com.simon.agentcraft.config;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.ser.LocalDateTimeSerializer;
import com.simon.agentcraft.masking.MaskingModule;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.TimeZone;

/**
 * 在 Spring Boot 默认 ObjectMapper 上叠加脱敏能力。
 *
 * <p>使用 {@link Jackson2ObjectMapperBuilderCustomizer} 而不是自建 {@code new ObjectMapper()}：
 * 自建实例会丢掉 Boot 自动注册的 JavaTimeModule 与 {@code spring.jackson.*} 配置，
 * 导致所有返回 {@link LocalDateTime} 的接口序列化失败（HTTP 500）。</p>
 */
@Slf4j
@Configuration
public class MaskingObjectMapper {

    static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer maskingJacksonCustomizer(MaskingModule maskingModule) {
        log.info("Jackson 已叠加脱敏模块");
        return builder -> builder
                .modulesToInstall(maskingModule)
                .serializerByType(LocalDateTime.class, new LocalDateTimeSerializer(DATE_TIME))
                .deserializerByType(LocalDateTime.class, new FlexibleLocalDateTimeDeserializer())
                .simpleDateFormat("yyyy-MM-dd HH:mm:ss")
                .timeZone(TimeZone.getTimeZone("Asia/Shanghai"))
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS,
                        DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .serializationInclusion(JsonInclude.Include.NON_NULL);
    }

    /**
     * 同时接受 "yyyy-MM-dd HH:mm:ss"（本系统输出格式）与 ISO-8601（"2026-01-01T08:00:00"）。
     */
    static class FlexibleLocalDateTimeDeserializer extends JsonDeserializer<LocalDateTime> {
        @Override
        public LocalDateTime deserialize(JsonParser p, DeserializationContext ctx) throws IOException {
            String text = p.getValueAsString();
            if (text == null || text.isBlank()) {
                return null;
            }
            return LocalDateTime.parse(text.trim().replace(' ', 'T'));
        }
    }
}
