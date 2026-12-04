package com.simon.agentcraft.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.simon.agentcraft.entity.SysAiConfig;
import com.simon.agentcraft.mapper.SysAiConfigMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * AI 配置初始化器
 *
 * <p>Spring 启动完毕后执行：
 * <ol>
 *   <li>若 sys_ai_config 表为空（首次部署），插入默认配置；敏感字段（API Key）从环境变量读取，不写入空值</li>
 *   <li>将全部配置原子加载到 AiConfigHolder 的内存快照</li>
 *   <li>用当前配置重建 LLM 模型实例</li>
 * </ol>
 */
@Slf4j
@Component
@Profile("!test")
@RequiredArgsConstructor
public class AiConfigInitializer implements ApplicationRunner {

    private final SysAiConfigMapper aiConfigMapper;
    private final AiConfigHolder aiConfigHolder;

    @Value("${BAILIAN_API_KEY:}")
    private String bailianApiKey;

    @Value("${TAVILY_API_KEY:}")
    private String tavilyApiKey;

    @Override
    public void run(ApplicationArguments args) {
        log.info("[AiConfigInitializer] 开始初始化 AI 配置...");

        // ① 首次部署时写入默认值
        long count = aiConfigMapper.selectCount(
                new LambdaQueryWrapper<SysAiConfig>().eq(SysAiConfig::getDeleted, 0));
        if (count == 0) {
            insertDefaults();
            log.info("[AiConfigInitializer] 已插入 {} 条默认配置", defaultConfigs().size());
        }

        // ② 从 DB 加载所有配置到内存（使用 merge 函数防止重复 key 抛异常）
        List<SysAiConfig> all = aiConfigMapper.selectList(
                new LambdaQueryWrapper<SysAiConfig>().eq(SysAiConfig::getDeleted, 0));
        Map<String, String> map = all.stream()
                .collect(Collectors.toMap(
                        SysAiConfig::getConfigKey,
                        SysAiConfig::getConfigValue,
                        (v1, v2) -> {
                            log.warn("[AiConfigInitializer] 发现重复配置 key，取后者: {} -> {}", v1, v2);
                            return v2;
                        }));
        aiConfigHolder.atomicUpdate(map);
        log.info("[AiConfigInitializer] 已加载 {} 条配置到内存", map.size());

        // ③ 构建初始 LLM 模型实例
        try {
            aiConfigHolder.refreshLlmModel();
            log.info("[AiConfigInitializer] AI 配置初始化完成");
        } catch (Exception e) {
            log.error("[AiConfigInitializer] 初始模型构建失败，系统将继续使用 Spring 自动配置的模型: {}", e.getMessage());
        }
    }

    // ======================== 默认配置 ========================

    private void insertDefaults() {
        for (SysAiConfig cfg : defaultConfigs()) {
            aiConfigMapper.insert(cfg);
        }
    }

    private List<SysAiConfig> defaultConfigs() {
        return Arrays.asList(
                build("rag", "rag.vector_top_k", "20", "integer", "向量召回 TopK", "向量检索返回的最大候选数量", "5", "100"),
                build("rag", "rag.bm25_top_k", "20", "integer", "BM25 召回 TopK", "关键词检索返回的最大候选数量", "5", "100"),
                build("rag", "rag.rrf_top_n", "25", "integer", "RRF 融合 TopN", "RRF 融合后保留的最大数量", "5", "200"),
                build("rag", "rag.rerank_top_k", "5", "integer", "重排序 TopK", "Cross-Encoder 重排序后的最终数量", "1", "20"),
                build("rag", "rag.rrf_k_constant", "60", "integer", "RRF 常数 K", "RRF 公式经验常数，值越大头部优势越小", "1", "200"),
                build("llm", "llm.model", "qwen-plus", "string", "对话模型", "qwen-turbo / qwen-plus / qwen-max", null, null),
                build("llm", "llm.streaming_temperature", "0.3", "float", "流式对话温度", "回答生成的随机性（0=确定性，1=随机）", "0.0", "2.0"),
                build("llm", "llm.chat_temperature", "0.1", "float", "改写/检查温度", "Query 改写和安全检查的温度参数", "0.0", "2.0"),
                build("llm", "llm.timeout_seconds", "60", "integer", "请求超时(秒)", "LLM 接口超时时间，流式加倍", "10", "300"),
                build("cache", "cache.freq_threshold", "3", "integer", "缓存频次阈值", "同一问题被问几次后触发缓存写入", "1", "100"),
                build("cache", "cache.ttl_hours", "2", "integer", "缓存 TTL(小时)", "缓存答案的保留时长", "1", "168"),
                build("safety", "safety.confidence_threshold", "0.3", "float", "置信度阈值", "低于此值触发知识库未匹配兜底", "0.0", "1.0"),
                // 基础连接配置：API Key 默认使用环境变量占位符，避免写入空值覆盖 application.yml
                build("connection", "llm.base_url", "https://dashscope.aliyuncs.com/compatible-mode", "string", "服务基础地址", "LLM 模型 API 服务的基础地址（兼容 OpenAI 格式）", null, null),
                build("connection", "llm.api_key", maskApiKey(bailianApiKey), "string", "API Key", "阿里云百炼 DashScope API Key，用于模型调用", null, null),
                build("connection", "llm.embedding_model", "text-embedding-v3", "string", "嵌入模型", "向量嵌入使用的模型名称", null, null),
                // 联网搜索配置
                build("web_search", "web_search.enabled", "false", "string", "启用联网搜索", "是否允许系统在知识库检索不足时自动调用互联网搜索", null, null),
                build("web_search", "web_search.tavily_api_key", maskApiKey(tavilyApiKey), "string", "Tavily API Key", "Tavily 联网搜索服务的 API Key", null, null),
                build("web_search", "web_search.tavily_endpoint", "https://api.tavily.com/search", "string", "Tavily 端点", "Tavily 搜索 API 的完整 URL 地址", null, null)
        );
    }

    /**
     * 敏感字段处理：若环境变量未设置，使用占位符而非空字符串，
     * 避免 application.yml 中的有效环境变量被空值覆盖。
     */
    private String maskApiKey(String key) {
        if (key == null || key.trim().isEmpty()) {
            return "${ENV_NOT_SET}";
        }
        return key;
    }

    private SysAiConfig build(String group, String key, String value, String type,
                               String label, String desc, String min, String max) {
        SysAiConfig cfg = new SysAiConfig();
        cfg.setGroupName(group);
        cfg.setConfigKey(key);
        cfg.setConfigValue(value);
        cfg.setDefaultValue(value);
        cfg.setValueType(type);
        cfg.setLabel(label);
        cfg.setDescription(desc);
        cfg.setMinValue(min);
        cfg.setMaxValue(max);
        cfg.setDeleted(0);
        return cfg;
    }
}
