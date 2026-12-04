package com.simon.agentcraft.watermark;

import com.simon.agentcraft.watermark.config.WatermarkProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import java.util.Base64;
import java.util.Map;

/**
 * 图片水印服务 - 基于盲水印（Blind Watermark）算法
 * 通过 Python 子服务调用实现 DWT 域水印嵌入
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ImageWatermarkService {

    private final WatermarkProperties watermarkProperties;
    private final RestTemplate restTemplate = new RestTemplate();

    /**
     * 嵌入图片水印
     */
    public byte[] embedImageWatermark(byte[] image, String userId) {
        if (!watermarkProperties.isEnabled()) {
            log.warn("水印功能未启用，跳过嵌入");
            return image;
        }
        if (image == null || image.length == 0) {
            return image;
        }

        try {
            String base64Image = Base64.getEncoder().encodeToString(image);
            String url = watermarkProperties.getImage().getPythonServiceUrl() + "/api/watermark/image/embed";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of(
                    "image", base64Image,
                    "watermark", userId,
                    "alpha", watermarkProperties.getImage().getAlpha(),
                    "dwt_level", watermarkProperties.getImage().getDwtLevel()
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
            ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                String resultBase64 = (String) response.getBody().get("image");
                if (resultBase64 != null) {
                    log.info("图片水印已嵌入: userIdHash={}, size={}", userId.hashCode(), image.length);
                    return Base64.getDecoder().decode(resultBase64);
                }
            }
            log.error("图片水印嵌入失败: status={}", response.getStatusCode());
            return image; // 失败返回原图
        } catch (Exception e) {
            log.error("图片水印嵌入异常", e);
            return image; // 失败返回原图，保证可用性
        }
    }

    /**
     * 提取图片水印
     */
    public String extractImageWatermark(byte[] image) {
        if (image == null || image.length == 0) {
            return null;
        }

        try {
            String base64Image = Base64.getEncoder().encodeToString(image);
            String url = watermarkProperties.getImage().getPythonServiceUrl() + "/api/watermark/image/extract";

            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> body = Map.of(
                    "image", base64Image,
                    "dwt_level", watermarkProperties.getImage().getDwtLevel()
            );

            HttpEntity<Map<String, Object>> request = new HttpEntity<>(body, headers);
            ResponseEntity<Map> response = restTemplate.postForEntity(url, request, Map.class);

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                String watermark = (String) response.getBody().get("watermark");
                log.info("图片水印已提取: detected={}", watermark != null);
                return watermark;
            }
            log.error("图片水印提取失败: status={}", response.getStatusCode());
            return null;
        } catch (Exception e) {
            log.error("图片水印提取异常", e);
            return null;
        }
    }

    /**
     * 检查图片是否包含水印（使用简化检测）
     */
    public boolean hasImageWatermark(byte[] image) {
        String extracted = extractImageWatermark(image);
        return extracted != null && !extracted.isEmpty();
    }
}
