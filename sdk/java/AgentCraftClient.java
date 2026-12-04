package com.simon.agentcraft.sdk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * AgentCraft-Claw Java SDK 客户端
 * <p>基于 OkHttp + Jackson，支持同步调用与流式 SSE。</p>
 */
public class AgentCraftClient {

    private final String apiKey;
    private final String baseUrl;
    private final String tenantId;
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public AgentCraftClient(String apiKey, String baseUrl, String tenantId) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.tenantId = tenantId;
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .build();
        this.objectMapper = new ObjectMapper();
    }

    public AgentCraftClient(String apiKey) {
        this(apiKey, "https://api.agentcraft.com", null);
    }

    public AgentCraftClient(String apiKey, String baseUrl) {
        this(apiKey, baseUrl, null);
    }

    private Headers buildHeaders() {
        Headers.Builder builder = new Headers.Builder()
                .add("X-API-Key", apiKey)
                .add("Content-Type", "application/json");
        if (tenantId != null) {
            builder.add("X-Tenant-Id", tenantId);
        }
        return builder.build();
    }

    private JsonNode request(String method, String path, String body) throws IOException {
        Request.Builder requestBuilder = new Request.Builder()
                .url(baseUrl + path)
                .headers(buildHeaders());
        if (body != null) {
            requestBuilder.method(method, RequestBody.create(body, MediaType.parse("application/json")));
        } else {
            requestBuilder.method(method, null);
        }
        try (Response response = httpClient.newCall(requestBuilder.build()).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code() + ": " + response.body().string());
            }
            String responseBody = response.body() != null ? response.body().string() : "{}";
            return objectMapper.readTree(responseBody);
        }
    }

    /**
     * 发起问答
     *
     * @param query  用户问题
     * @param kbIds  限定知识库ID列表
     * @param stream 是否流式（预留扩展）
     * @return API 响应 JSON
     * @throws IOException 请求异常
     */
    public JsonNode chat(String query, List<Long> kbIds, boolean stream) throws IOException {
        StringBuilder path = new StringBuilder("/api/v2/chat/stream?message=").append(query);
        if (kbIds != null && !kbIds.isEmpty()) {
            path.append("&kbIds=").append(String.join(",", kbIds.stream().map(String::valueOf).toList()));
        }
        return request("GET", path.toString(), null);
    }

    /**
     * 流式问答（SSE 回调）
     *
     * @param query     用户问题
     * @param onMessage 行级回调
     * @param kbIds     限定知识库ID列表
     */
    public void streamChat(String query, java.util.function.Consumer<String> onMessage, List<Long> kbIds) throws IOException {
        StringBuilder url = new StringBuilder(baseUrl).append("/api/v2/chat/stream?message=").append(query);
        if (kbIds != null && !kbIds.isEmpty()) {
            url.append("&kbIds=").append(String.join(",", kbIds.stream().map(String::valueOf).toList()));
        }
        Request request = new Request.Builder()
                .url(url.toString())
                .headers(buildHeaders())
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code());
            }
            if (response.body() != null) {
                try (java.io.BufferedReader reader = new java.io.BufferedReader(response.body().charStream())) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        onMessage.accept(line);
                    }
                }
            }
        }
    }

    /**
     * 上传文档
     *
     * @param filePath 本地文件路径
     * @param kbName   知识库名称
     * @return API 响应 JSON
     * @throws IOException 请求异常
     */
    public JsonNode uploadDocument(String filePath, String kbName) throws IOException {
        java.io.File file = new java.io.File(filePath);
        RequestBody requestBody = new MultipartBody.Builder()
                .setType(MultipartBody.FORM)
                .addFormDataPart("file", file.getName(), RequestBody.create(file, MediaType.parse("application/octet-stream")))
                .addFormDataPart("name", kbName)
                .addFormDataPart("category", "default")
                .build();
        Request request = new Request.Builder()
                .url(baseUrl + "/api/v2/kb/upload")
                .header("X-API-Key", apiKey)
                .post(requestBody)
                .build();
        try (Response response = httpClient.newCall(request).execute()) {
            if (!response.isSuccessful()) {
                throw new IOException("HTTP " + response.code() + ": " + response.body().string());
            }
            String responseBody = response.body() != null ? response.body().string() : "{}";
            return objectMapper.readTree(responseBody);
        }
    }

    /**
     * 创建知识库（预留扩展接口）
     *
     * @param name        名称
     * @param description 描述
     * @return 暂未实现
     */
    public JsonNode createKnowledgeBase(String name, String description) {
        throw new UnsupportedOperationException("请使用 uploadDocument 方法上传文件并创建知识库");
    }

    /**
     * 列出知识库
     *
     * @param page     页码
     * @param size     每页大小
     * @param category 分类
     * @return API 响应 JSON
     * @throws IOException 请求异常
     */
    public JsonNode listKnowledgeBases(int page, int size, String category) throws IOException {
        StringBuilder path = new StringBuilder("/api/v2/kb/list?page=").append(page).append("&size=").append(size);
        if (category != null) {
            path.append("&category=").append(category);
        }
        return request("GET", path.toString(), null);
    }

    /**
     * 获取知识库详情
     *
     * @param kbId 知识库ID
     * @return API 响应 JSON
     * @throws IOException 请求异常
     */
    public JsonNode getKnowledgeBase(long kbId) throws IOException {
        return request("GET", "/api/v2/kb/" + kbId, null);
    }

    /**
     * 删除知识库
     *
     * @param kbId 知识库ID
     * @return API 响应 JSON
     * @throws IOException 请求异常
     */
    public JsonNode deleteKnowledgeBase(long kbId) throws IOException {
        return request("DELETE", "/api/v2/kb/" + kbId, null);
    }

    /**
     * 查询 Craft 状态
     *
     * @param craftId Craft ID
     * @return API 响应 JSON
     * @throws IOException 请求异常
     */
    public JsonNode getCraftStatus(String craftId) throws IOException {
        return request("GET", "/api/craft/" + craftId + "/status", null);
    }

    /**
     * 提交 Craft 反馈
     *
     * @param craftId Craft ID
     * @param rating  评分
     * @param comment 评论
     * @return API 响应 JSON
     * @throws IOException 请求异常
     */
    public JsonNode submitCraftFeedback(String craftId, int rating, String comment) throws IOException {
        String body = objectMapper.writeValueAsString(Map.of("rating", rating, "comment", comment));
        return request("POST", "/api/craft/" + craftId + "/feedback", body);
    }
}
