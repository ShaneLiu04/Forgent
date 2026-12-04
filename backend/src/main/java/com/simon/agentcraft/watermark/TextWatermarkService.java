package com.simon.agentcraft.watermark;

import com.simon.agentcraft.watermark.config.WatermarkProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

/**
 * 文本水印服务 - 使用不可见 Unicode 字符嵌入用户 ID
 * 不影响文本可读性，通过统计分析可溯源
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TextWatermarkService {

    private final WatermarkProperties watermarkProperties;

    // 零宽字符映射表：二进制位 -> 不可见字符
    private static final String[] INVISIBLE_CHARS = {
            "\u200B",  // 零宽空格 (ZWS)
            "\u200D",  // 零宽连接符 (ZWJ)
            "\u200C",  // 零宽非连接符 (ZWNJ)
            "\uFEFF",  // 零宽非断空格 (BOM)
    };

    /**
     * 水印起止分隔符。只能由载荷不使用的字符（ZWNJ、BOM）组成：
     * 载荷只用 ZWS/ZWJ 表示 0/1，若分隔符也用它们，任何含 "010" 的载荷都会被误判为结束标记。
     */
    private static final String DELIMITER = "\u200C\uFEFF\u200C";

    /**
     * 嵌入文本水印 - 将用户 ID 编码为不可见 Unicode 字符
     */
    public String embedTextWatermark(String text, String userId) {
        if (!watermarkProperties.isEnabled()) {
            log.warn("水印功能未启用，跳过嵌入");
            return text;
        }
        if (text == null || text.isEmpty()) {
            return text;
        }
        if (userId == null || userId.isEmpty()) {
            return text;
        }

        try {
            // 将用户 ID 编码为 Base64 后转为二进制字符串
            String base64UserId = Base64.getEncoder().encodeToString(userId.getBytes(StandardCharsets.UTF_8));
            String binaryString = stringToBinary(base64UserId);

            // 将二进制转换为不可见字符
            StringBuilder watermark = new StringBuilder();
            watermark.append(DELIMITER);
            for (char bit : binaryString.toCharArray()) {
                int index = bit == '0' ? 0 : 1;
                watermark.append(INVISIBLE_CHARS[index]);
            }
            watermark.append(DELIMITER);

            // 将水印插入到文本末尾（不影响可读性）
            String result = text + watermark.toString();
            log.info("文本水印已嵌入: userIdHash={}, length={}", userId.hashCode(), watermark.length());
            return result;
        } catch (Exception e) {
            log.error("文本水印嵌入失败", e);
            return text; // 失败时返回原文本，保证可用性
        }
    }

    /**
     * 提取文本水印 - 从不可见字符中解码用户 ID
     */
    public String extractTextWatermark(String text) {
        if (text == null || text.isEmpty()) {
            return null;
        }

        try {
            // 查找水印分隔符
            int startIdx = text.indexOf(DELIMITER);
            if (startIdx == -1) {
                return null; // 未找到水印
            }
            int endIdx = text.indexOf(DELIMITER, startIdx + DELIMITER.length());
            if (endIdx == -1) {
                return null; // 水印不完整
            }

            // 提取水印部分
            String watermark = text.substring(startIdx + DELIMITER.length(), endIdx);

            // 将不可见字符转换回二进制
            StringBuilder binaryBuilder = new StringBuilder();
            for (char c : watermark.toCharArray()) {
                String ch = String.valueOf(c);
                if (ch.equals(INVISIBLE_CHARS[0])) {
                    binaryBuilder.append('0');
                } else if (ch.equals(INVISIBLE_CHARS[1])) {
                    binaryBuilder.append('1');
                }
                // 忽略其他字符
            }

            String binaryString = binaryBuilder.toString();
            if (binaryString.length() < 8) {
                return null; // 数据太短，不是有效水印
            }

            // 二进制转 Base64
            String base64UserId = binaryToString(binaryString);
            // Base64 解码
            byte[] decoded = Base64.getDecoder().decode(base64UserId);
            String userId = new String(decoded, StandardCharsets.UTF_8);

            log.info("文本水印已提取: userIdHash={}", userId.hashCode());
            return userId;
        } catch (Exception e) {
            log.error("文本水印提取失败", e);
            return null;
        }
    }

    /**
     * 检查文本是否包含水印
     */
    public boolean hasWatermark(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        return text.contains(DELIMITER);
    }

    /**
     * 移除文本水印
     */
    public String removeWatermark(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        int startIdx = text.indexOf(DELIMITER);
        if (startIdx == -1) {
            return text;
        }
        int endIdx = text.indexOf(DELIMITER, startIdx + DELIMITER.length());
        if (endIdx == -1) {
            return text;
        }
        return text.substring(0, startIdx) + text.substring(endIdx + DELIMITER.length());
    }

    // 辅助方法：字符串 -> 二进制字符串
    private String stringToBinary(String input) {
        StringBuilder sb = new StringBuilder();
        for (char c : input.toCharArray()) {
            String binary = String.format("%8s", Integer.toBinaryString(c)).replace(' ', '0');
            sb.append(binary);
        }
        return sb.toString();
    }

    // 辅助方法：二进制字符串 -> 字符串
    private String binaryToString(String binary) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < binary.length(); i += 8) {
            if (i + 8 <= binary.length()) {
                String byteStr = binary.substring(i, i + 8);
                int charCode = Integer.parseInt(byteStr, 2);
                sb.append((char) charCode);
            }
        }
        return sb.toString();
    }
}
