package com.simon.agentcraft.watermark;

import com.alibaba.fastjson2.JSON;
import com.simon.agentcraft.watermark.config.WatermarkProperties;
import com.simon.agentcraft.watermark.dto.C2paMetadataDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.when;

/**
 * C2PA 内容凭证服务单元测试
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class C2paServiceTest {

    @Mock
    private WatermarkProperties watermarkProperties;

    @InjectMocks
    private C2paService c2paService;

    @BeforeEach
    void setUp() {
        WatermarkProperties.C2pa c2paConfig = new WatermarkProperties.C2pa();
        c2paConfig.setEnabled(false);
        c2paConfig.setPythonServiceUrl("http://localhost:5000");
        when(watermarkProperties.getC2pa()).thenReturn(c2paConfig);
    }

    @Test
    void testBuildMetadata() {
        String model = "qwen-plus";
        String userId = "user-123";
        String tenantId = "tenant-1";
        Map<String, Object> params = new HashMap<>();
        params.put("temperature", 0.7);

        Map<String, Object> metadata = c2paService.buildMetadata(model, userId, tenantId, params);

        assertEquals(model, metadata.get("model"));
        assertEquals(userId, metadata.get("userId"));
        assertEquals(tenantId, metadata.get("tenantId"));
        assertEquals("AgentCraft-Claw", metadata.get("application"));
        assertNotNull(metadata.get("generationTime"));
        assertEquals(params, metadata.get("generationParams"));
    }

    @Test
    void testSignContent_WhenDisabled() {
        byte[] content = "test content".getBytes();
        Map<String, Object> metadata = new HashMap<>();

        Map<String, Object> result = c2paService.signContent(content, "text", metadata);

        assertNotNull(result);
        assertEquals(content, result.get("content"));
        assertEquals("text", result.get("contentType"));
        assertEquals(false, result.get("signed"));
    }

    @Test
    void testVerifyContent_EmptyContent() {
        Map<String, Object> result = c2paService.verifyContent(new byte[0]);
        assertNotNull(result);
        assertEquals(false, result.get("valid"));
    }

    @Test
    void testBuildMetadata_NullParams() {
        Map<String, Object> metadata = c2paService.buildMetadata("test-model", "user-1", null, null);
        assertNotNull(metadata.get("generationParams"));
    }
}
