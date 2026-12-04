package com.simon.agentcraft.multimodal.ocr;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.Base64;
import java.util.List;

/**
 * OCR 文字识别服务
 *
 * <p>支持多种引擎模式：
 * <ul>
 *   <li>OLLAMA：通过 HTTP 调用本地 Ollama 多模态模型（如 llava）进行 OCR</li>
 *   <li>TESSERACT：通过 tesseract4j 或外部 Tesseract 服务（预留扩展）</li>
 *   <li>MOCK：当所有引擎失败时，返回空结果，不阻塞主流程</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OcrService {

    private final RestTemplate restTemplate = new RestTemplate();

    /** OCR 引擎选择：OLLAMA / TESSERACT / MOCK */
    @Value("${multimodal.ocr.engine:OLLAMA}")
    private String ocrEngine;

    /** Ollama 服务地址 */
    @Value("${multimodal.ocr.ollama-url:http://localhost:11434}")
    private String ollamaUrl;

    /** Ollama OCR 模型名称 */
    @Value("${multimodal.ocr.ollama-model:llava}")
    private String ollamaModel;

    /** 单次 OCR 超时（秒） */
    @Value("${multimodal.ocr.timeout-seconds:60}")
    private int ocrTimeoutSeconds;

    /**
     * 对图片进行 OCR 识别
     *
     * @param imageBase64 图片 Base64 编码
     * @param mimeType    图片 MIME 类型（如 image/png）
     * @return OCR 识别结果
     */
    public OcrResult recognize(String imageBase64, String mimeType) {
        long start = System.currentTimeMillis();

        try {
            switch (ocrEngine.toUpperCase()) {
                case "OLLAMA":
                    return recognizeByOllama(imageBase64, start);
                case "TESSERACT":
                    return recognizeByTesseract(imageBase64, start);
                case "MOCK":
                    return OcrResult.success("[OCR MOCK 模式] 未启用真实 OCR 引擎", 0.0f, System.currentTimeMillis() - start);
                default:
                    log.warn("[OcrService] 未知的 OCR 引擎: {}，回退到 MOCK", ocrEngine);
                    return OcrResult.success("", 0.0f, System.currentTimeMillis() - start);
            }
        } catch (Exception e) {
            log.error("[OcrService] OCR 识别失败", e);
            return OcrResult.failure("OCR 识别失败: " + e.getMessage());
        }
    }

    /**
     * 对图片字节数组进行 OCR 识别
     */
    public OcrResult recognize(byte[] imageBytes, String mimeType) {
        String base64 = Base64.getEncoder().encodeToString(imageBytes);
        return recognize(base64, mimeType);
    }

    /**
     * 批量 OCR 识别
     */
    public List<OcrResult> recognizeBatch(List<String> imageBase64List, String mimeType) {
        return imageBase64List.stream()
                .map(img -> recognize(img, mimeType))
                .toList();
    }

    // ==================== Ollama 引擎 ====================

    private OcrResult recognizeByOllama(String imageBase64, long startTime) {
        String prompt = "Please extract all readable text from this image. " +
                "Output only the extracted text, no extra commentary. " +
                "If the image contains no text, output an empty string.";

        try {
            // 构造 Ollama /api/generate 请求体
            OllamaGenerateRequest request = new OllamaGenerateRequest();
            request.setModel(ollamaModel);
            request.setPrompt(prompt);
            request.setImages(List.of(imageBase64));
            request.setStream(false);

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            HttpEntity<OllamaGenerateRequest> entity = new HttpEntity<>(request, headers);

            ResponseEntity<OllamaGenerateResponse> response = restTemplate.exchange(
                    ollamaUrl + "/api/generate",
                    HttpMethod.POST,
                    entity,
                    OllamaGenerateResponse.class);

            if (response.getBody() == null || response.getBody().getResponse() == null) {
                return OcrResult.failure("Ollama 返回空结果");
            }

            String extractedText = response.getBody().getResponse().trim();
            long elapsed = System.currentTimeMillis() - startTime;

            log.info("[OcrService] Ollama OCR 成功，耗时 {}ms，文本长度 {}", elapsed, extractedText.length());
            return OcrResult.success(extractedText, 85.0f, elapsed);

        } catch (Exception e) {
            log.error("[OcrService] Ollama OCR 调用失败", e);
            return OcrResult.failure("Ollama OCR 失败: " + e.getMessage());
        }
    }

    // ==================== Tesseract 引擎（预留） ====================

    private OcrResult recognizeByTesseract(String imageBase64, long startTime) {
        // 预留：可通过 tesseract4j 库或外部 HTTP 服务调用 Tesseract
        // 当前版本回退到 Ollama
        log.warn("[OcrService] Tesseract 引擎尚未实现，回退到 Ollama");
        return recognizeByOllama(imageBase64, startTime);
    }

    // ==================== 内部 DTO ====================

    @lombok.Data
    static class OllamaGenerateRequest {
        private String model;
        private String prompt;
        private List<String> images;
        private boolean stream;
    }

    @lombok.Data
    static class OllamaGenerateResponse {
        private String response;
        private boolean done;
        private String done_reason;
    }
}
