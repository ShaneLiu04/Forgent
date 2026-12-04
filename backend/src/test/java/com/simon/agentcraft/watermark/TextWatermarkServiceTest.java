package com.simon.agentcraft.watermark;

import com.simon.agentcraft.watermark.config.WatermarkProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 文本水印服务单元测试
 */
@ExtendWith(MockitoExtension.class)
class TextWatermarkServiceTest {

    @Mock
    private WatermarkProperties watermarkProperties;

    @InjectMocks
    private TextWatermarkService textWatermarkService;

    @BeforeEach
    void setUp() {
        lenient().when(watermarkProperties.isEnabled()).thenReturn(true);
    }

    @Test
    void testEmbedAndExtractWatermark() {
        String originalText = "这是一段需要加水印的中文文本内容。";
        String userId = "user-123456";

        // 嵌入水印
        String watermarked = textWatermarkService.embedTextWatermark(originalText, userId);
        assertNotNull(watermarked);
        // 水印文本应包含不可见字符，长度大于原文本
        assertTrue(watermarked.length() > originalText.length());

        // 提取水印
        String extractedUserId = textWatermarkService.extractTextWatermark(watermarked);
        assertEquals(userId, extractedUserId);
    }

    @Test
    void testEmbedWatermark_WhenDisabled() {
        when(watermarkProperties.isEnabled()).thenReturn(false);
        String originalText = "测试文本";
        String userId = "user-1";

        String result = textWatermarkService.embedTextWatermark(originalText, userId);
        assertEquals(originalText, result);
    }

    @Test
    void testExtractWatermark_NoWatermark() {
        String plainText = "这是一段没有水印的普通文本。";
        String extracted = textWatermarkService.extractTextWatermark(plainText);
        assertNull(extracted);
    }

    @Test
    void testHasWatermark() {
        String originalText = "测试文本";
        String userId = "user-2";
        String watermarked = textWatermarkService.embedTextWatermark(originalText, userId);

        assertTrue(textWatermarkService.hasWatermark(watermarked));
        assertFalse(textWatermarkService.hasWatermark(originalText));
    }

    @Test
    void testRemoveWatermark() {
        String originalText = "需要去除水印的文本内容。";
        String userId = "user-3";
        String watermarked = textWatermarkService.embedTextWatermark(originalText, userId);

        String cleaned = textWatermarkService.removeWatermark(watermarked);
        assertEquals(originalText, cleaned);
    }

    @Test
    void testEmbedWatermark_EmptyText() {
        String result = textWatermarkService.embedTextWatermark("", "user-1");
        assertEquals("", result);
    }

    @Test
    void testEmbedWatermark_NullUserId() {
        String originalText = "测试文本";
        String result = textWatermarkService.embedTextWatermark(originalText, null);
        assertEquals(originalText, result);
    }
}
