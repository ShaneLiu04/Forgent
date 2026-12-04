package com.simon.agentcraft.entity.dto.studio;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 与自定义 Agent 对话的请求
 */
@Data
public class AgentChatRequest {

    @NotBlank(message = "消息不能为空")
    @Size(max = 8000, message = "消息不能超过 8000 字")
    private String message;

    /** 最近的对话历史（前端维护），服务端只取最后若干轮 */
    @Valid
    @Size(max = 40, message = "历史消息过多")
    private List<HistoryTurn> history = new ArrayList<>();

    @Data
    public static class HistoryTurn {
        private String role;
        @Size(max = 8000)
        private String content;
    }
}
