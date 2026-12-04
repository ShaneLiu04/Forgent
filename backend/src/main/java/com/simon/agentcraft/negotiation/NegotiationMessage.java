package com.simon.agentcraft.negotiation;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/**
 * 协商消息
 * <p>
 * 用于 Agent 之间的动态协商通信，支持多种消息类型（提议、接受、拒绝、反提议、通知、查询）。
 * 每条消息包含发送方、接收方、协商会话 ID、优先级和时间戳，确保协商过程可追溯。
 * </p>
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NegotiationMessage {

    /** 消息唯一标识 */
    private String messageId;

    /** 发送方 Agent ID */
    private String senderId;

    /** 接收方 Agent ID（广播时可为空） */
    private String receiverId;

    /** 所属协商会话 ID */
    private String negotiationId;

    /** 消息类型 */
    private MessageType type;

    /** 消息内容（JSON 或纯文本） */
    private String content;

    /** 消息时间戳 */
    private Instant timestamp;

    /** 优先级（数值越大优先级越高） */
    private int priority;

    /**
     * 协商消息类型枚举
     */
    public enum MessageType {
        /** 提议：提交一个方案或投标 */
        PROPOSE,
        /** 接受：同意对方提议 */
        ACCEPT,
        /** 拒绝：拒绝对方提议 */
        REJECT,
        /** 反提议：对原提议提出修改方案 */
        COUNTER,
        /** 通知：广播状态或信息 */
        INFORM,
        /** 查询：请求信息或状态 */
        QUERY
    }
}
