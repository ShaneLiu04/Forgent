package com.simon.agentcraft.controller;

import com.simon.agentcraft.common.result.Result;
import com.simon.agentcraft.craft.CraftEngine;
import com.simon.agentcraft.entity.CraftFeedback;
import com.simon.agentcraft.entity.dto.CraftAsyncRequestDTO;
import com.simon.agentcraft.entity.dto.CraftResumeRequestDTO;
import com.simon.agentcraft.mapper.CraftFeedbackMapper;
import com.simon.agentcraft.mapper.CraftMapper;
import com.simon.agentcraft.service.UserService;
import com.simon.agentcraft.entity.Craft;
import com.simon.agentcraft.support.MybatisPlusTestSupport;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.mockito.Mockito.lenient;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/**
 * CraftController 单元测试
 */
@ExtendWith(MockitoExtension.class)
class CraftControllerTest {

    @Mock
    private CraftEngine craftEngine;

    @Mock
    private CraftMapper craftMapper;

    @Mock
    private CraftFeedbackMapper craftFeedbackMapper;

    @Mock
    private UserService userService;

    private CraftController controller;

    @BeforeAll
    static void initTableInfo() {
        MybatisPlusTestSupport.initTableInfo(Craft.class);
    }

    @BeforeEach
    void setUp() {
        controller = new CraftController(craftEngine, craftMapper, craftFeedbackMapper, userService);
        lenient().when(userService.getCurrentUserId()).thenReturn(1L);
    }

    @Test
    void asyncExecuteShouldReturnCraftId() {
        when(craftEngine.execute(anyString(), anyString(), any(), any())).thenReturn("craft-123");

        CraftAsyncRequestDTO dto = new CraftAsyncRequestDTO();
        dto.setGoal("测试目标");
        dto.setKbIds(Collections.singletonList(1L));

        Result<String> result = controller.asyncExecute(dto);
        assertEquals(200, result.getCode());
        assertEquals("craft-123", result.getData());
    }

    @Test
    void resumeShouldInvokeEngine() {
        CraftResumeRequestDTO dto = new CraftResumeRequestDTO();
        dto.setResponse("继续执行");

        Result<Void> result = controller.resume("craft-123", dto);
        assertEquals(200, result.getCode());
        verify(craftEngine, times(1)).resume("craft-123", "继续执行");
    }

    @Test
    void submitFeedbackShouldPersist() {
        when(craftFeedbackMapper.insert(any(CraftFeedback.class))).thenReturn(1);

        Map<String, Object> request = new HashMap<>();
        request.put("rating", 1);
        request.put("comment", "很好");

        Result<Void> result = controller.submitFeedback("craft-123", request);
        assertEquals(200, result.getCode());
        verify(craftFeedbackMapper, times(1)).insert(any(CraftFeedback.class));
        verify(craftMapper, times(1)).update(isNull(), any());
    }

    @Test
    void resumeShouldRejectOtherUsersCraft() {
        Craft craft = new Craft();
        craft.setCraftId("craft-123");
        craft.setUserId(2L);
        when(craftMapper.selectByCraftId("craft-123")).thenReturn(craft);
        CraftResumeRequestDTO dto = new CraftResumeRequestDTO();
        dto.setResponse("确认");

        Result<Void> result = controller.resume("craft-123", dto);

        assertNotEquals(200, result.getCode());
        verify(craftEngine, never()).resume(anyString(), anyString());
    }

    @Test
    void statusShouldHideOtherUsersCraft() {
        Craft craft = new Craft();
        craft.setCraftId("craft-123");
        craft.setUserId(2L);
        when(craftMapper.selectByCraftId("craft-123")).thenReturn(craft);

        assertNotEquals(200, controller.getStatus("craft-123").getCode());
    }
}
