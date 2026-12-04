package com.simon.agentcraft.service;

import com.simon.agentcraft.entity.dto.AlertmanagerWebhookDTO;
import com.simon.agentcraft.entity.vo.AlertEventVO;

import java.util.List;

/**
 * 告警通知服务：接收 Alertmanager webhook，完成归一化、去重、存储与后续分发。
 */
public interface AlertNotificationService {

    /**
     * 处理 Alertmanager 推送的 webhook 负载。
     *
     * @param payload Alertmanager 原始负载
     * @return 本次实际新增或更新的告警事件数量
     */
    int handleWebhook(AlertmanagerWebhookDTO payload);

    /**
     * 获取最近接收到的告警事件，按时间倒序。
     *
     * @param limit 最大返回条数
     * @return 告警事件列表
     */
    List<AlertEventVO> recentEvents(int limit);

    /**
     * 按指纹删除已存储的告警（例如管理员确认后移除）。
     *
     * @param fingerprint 告警指纹
     * @return 是否删除成功
     */
    boolean acknowledge(String fingerprint);

    /**
     * 将单个告警事件分发到所有已启用的真实通知通道。
     *
     * <p>由 {@link #handleWebhook(AlertmanagerWebhookDTO)} 内部自动调用，也可通过
     * {@code /api/internal/alerts/notify/{channel}} 端点手动触发单通道发送。</p>
     *
     * @param event 标准化告警事件
     */
    void dispatchToChannels(AlertEventVO event);

    /**
     * 将单个告警事件分发到指定名称的通知通道。
     *
     * @param event     标准化告警事件
     * @param channelName 通道名称：dingtalk / wechat_work / feishu / sms / email
     */
    void dispatchToChannel(AlertEventVO event, String channelName);
}
