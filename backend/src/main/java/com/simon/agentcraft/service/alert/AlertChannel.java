package com.simon.agentcraft.service.alert;

import com.simon.agentcraft.entity.vo.AlertEventVO;

/**
 * 告警通知通道 SPI。
 */
public interface AlertChannel {

    /**
     * 通道名称（dingtalk / wechat_work / feishu / sms / email）
     */
    String getName();

    /**
     * 是否已启用
     */
    boolean isEnabled();

    /**
     * 发送告警事件
     *
     * @param event 标准化后的告警事件
     */
    void send(AlertEventVO event);
}
