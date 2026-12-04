package com.simon.agentcraft.watermark;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.watermark.config.WatermarkProperties;
import com.simon.agentcraft.watermark.dto.C2paMetadataDTO;
import com.simon.agentcraft.watermark.dto.ImageWatermarkDTO;
import com.simon.agentcraft.watermark.dto.TextWatermarkDTO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.web.bind.annotation.*;

import java.util.Base64;
import java.util.Map;

/**
 * 水印 API 控制器
 */
@Slf4j
@RestController
@RequestMapping("/api/watermark")
@RequiredArgsConstructor
public class WatermarkController {

    private final TextWatermarkService textWatermarkService;
    private final ImageWatermarkService imageWatermarkService;
    private final C2paService c2paService;
    private final WatermarkProperties watermarkProperties;

    /**
     * 文本加水印
     */
    @PostMapping("/text")
    public Result<TextWatermarkDTO> embedTextWatermark(@RequestBody TextWatermarkDTO dto) {
        if (!watermarkProperties.isEnabled()) {
            return Result.error("水印功能未启用");
        }
        String watermarked = textWatermarkService.embedTextWatermark(dto.getText(), dto.getUserId());
        dto.setWatermarkedText(watermarked);
        return Result.success(dto);
    }

    /**
     * 提取文本水印
     */
    @PostMapping("/text/extract")
    public Result<TextWatermarkDTO> extractTextWatermark(@RequestBody TextWatermarkDTO dto) {
        if (!watermarkProperties.isEnabled()) {
            return Result.error("水印功能未启用");
        }
        String extracted = textWatermarkService.extractTextWatermark(dto.getText());
        dto.setExtractedWatermark(extracted);
        dto.setWatermarkDetected(extracted != null);
        return Result.success(dto);
    }

    /**
     * 检查文本是否包含水印
     */
    @PostMapping("/text/check")
    public Result<Map<String, Object>> checkTextWatermark(@RequestBody Map<String, String> request) {
        if (!watermarkProperties.isEnabled()) {
            return Result.error("水印功能未启用");
        }
        String text = request.get("text");
        boolean hasWatermark = textWatermarkService.hasWatermark(text);
        return Result.success(Map.of(
                "hasWatermark", hasWatermark,
                "text", text
        ));
    }

    /**
     * 图片加水印
     */
    @PostMapping("/image")
    public Result<ImageWatermarkDTO> embedImageWatermark(@RequestBody ImageWatermarkDTO dto) {
        if (!watermarkProperties.isEnabled()) {
            return Result.error("水印功能未启用");
        }
        if (dto.getImageBase64() == null || dto.getImageBase64().isEmpty()) {
            return Result.error("图片数据不能为空");
        }
        try {
            byte[] image = Base64.getDecoder().decode(dto.getImageBase64());
            byte[] watermarked = imageWatermarkService.embedImageWatermark(image, dto.getUserId());
            dto.setWatermarkedImageBase64(Base64.getEncoder().encodeToString(watermarked));
            return Result.success(dto);
        } catch (IllegalArgumentException e) {
            return Result.error("图片 Base64 格式无效");
        }
    }

    /**
     * 提取图片水印
     */
    @PostMapping("/image/extract")
    public Result<ImageWatermarkDTO> extractImageWatermark(@RequestBody ImageWatermarkDTO dto) {
        if (!watermarkProperties.isEnabled()) {
            return Result.error("水印功能未启用");
        }
        if (dto.getImageBase64() == null || dto.getImageBase64().isEmpty()) {
            return Result.error("图片数据不能为空");
        }
        try {
            byte[] image = Base64.getDecoder().decode(dto.getImageBase64());
            String extracted = imageWatermarkService.extractImageWatermark(image);
            dto.setExtractedWatermark(extracted);
            dto.setWatermarkDetected(extracted != null);
            return Result.success(dto);
        } catch (IllegalArgumentException e) {
            return Result.error("图片 Base64 格式无效");
        }
    }

    /**
     * C2PA 签名内容
     */
    @PostMapping("/c2pa/sign")
    public Result<Map<String, Object>> signC2pa(@RequestBody C2paMetadataDTO dto) {
        if (!watermarkProperties.isEnabled() || !watermarkProperties.getC2pa().isEnabled()) {
            return Result.error("C2PA 功能未启用");
        }
        if (dto.getContentBase64() == null || dto.getContentBase64().isEmpty()) {
            return Result.error("内容数据不能为空");
        }
        try {
            byte[] content = Base64.getDecoder().decode(dto.getContentBase64());
            Map<String, Object> metadata = c2paService.buildMetadata(
                    dto.getModel(), dto.getUserId(), dto.getTenantId(), dto.getGenerationParams()
            );
            Map<String, Object> result = c2paService.signContent(content, dto.getContentType(), metadata);
            byte[] signedContent = (byte[]) result.get("content");
            result.put("content", Base64.getEncoder().encodeToString(signedContent));
            return Result.success(result);
        } catch (IllegalArgumentException e) {
            return Result.error("内容 Base64 格式无效");
        }
    }

    /**
     * C2PA 验证内容
     */
    @PostMapping("/c2pa/verify")
    public Result<Map<String, Object>> verifyC2pa(@RequestBody Map<String, String> request) {
        if (!watermarkProperties.isEnabled() || !watermarkProperties.getC2pa().isEnabled()) {
            return Result.error("C2PA 功能未启用");
        }
        String contentBase64 = request.get("contentBase64");
        if (contentBase64 == null || contentBase64.isEmpty()) {
            return Result.error("内容数据不能为空");
        }
        try {
            byte[] content = Base64.getDecoder().decode(contentBase64);
            Map<String, Object> result = c2paService.verifyContent(content);
            return Result.success(result);
        } catch (IllegalArgumentException e) {
            return Result.error("内容 Base64 格式无效");
        }
    }

    /**
     * 检查水印功能是否启用
     */
    @GetMapping("/enabled")
    public Result<Map<String, Object>> isEnabled() {
        return Result.success(Map.of(
                "watermark", watermarkProperties.isEnabled(),
                "c2pa", watermarkProperties.getC2pa().isEnabled()
        ));
    }
}
