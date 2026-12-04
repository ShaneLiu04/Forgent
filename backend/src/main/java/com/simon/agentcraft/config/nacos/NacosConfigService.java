package com.simon.agentcraft.config.nacos;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.alibaba.nacos.api.config.ConfigService;
import com.alibaba.nacos.api.config.ConfigType;
import com.alibaba.nacos.api.exception.NacosException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * Nacos 配置操作服务
 * 提供配置的发布、读取、删除和历史查询能力
 */
@Slf4j
@Service
@ConditionalOnProperty(prefix = "nacos", name = "enabled", havingValue = "true")
@RequiredArgsConstructor
public class NacosConfigService {

    private final ConfigService configService;
    private final NacosConfig nacosConfig;

    /**
     * 发布配置到 Nacos
     *
     * @param dataId  配置数据 ID
     * @param content 配置内容（YAML 格式）
     * @return true 表示发布成功
     */
    public boolean publishConfig(String dataId, String content) {
        return publishConfig(dataId, content, ConfigType.YAML);
    }

    /**
     * 发布配置到 Nacos
     *
     * @param dataId  配置数据 ID
     * @param content 配置内容
     * @param type    配置类型（YAML/PROPERTIES/JSON）
     * @return true 表示发布成功
     */
    public boolean publishConfig(String dataId, String content, ConfigType type) {
        try {
            boolean result = configService.publishConfig(dataId, nacosConfig.getGroup(), content, type.getType());
            if (result) {
                log.info("[NacosConfigService] 配置发布成功: dataId={}, group={}, type={}", dataId, nacosConfig.getGroup(), type);
            } else {
                log.warn("[NacosConfigService] 配置发布失败: dataId={}", dataId);
            }
            return result;
        } catch (NacosException e) {
            log.error("[NacosConfigService] 配置发布异常: dataId={}", dataId, e);
            return false;
        }
    }

    /**
     * 从 Nacos 读取配置
     *
     * @param dataId 配置数据 ID
     * @return 配置内容，若不存在或读取失败则返回 null
     */
    public String getConfig(String dataId) {
        try {
            String content = configService.getConfig(dataId, nacosConfig.getGroup(), 3000);
            log.info("[NacosConfigService] 配置读取成功: dataId={}, length={}", dataId, content != null ? content.length() : 0);
            return content;
        } catch (NacosException e) {
            log.error("[NacosConfigService] 配置读取异常: dataId={}", dataId, e);
            return null;
        }
    }

    /**
     * 删除 Nacos 配置
     *
     * @param dataId 配置数据 ID
     * @return true 表示删除成功
     */
    public boolean deleteConfig(String dataId) {
        try {
            boolean result = configService.removeConfig(dataId, nacosConfig.getGroup());
            if (result) {
                log.info("[NacosConfigService] 配置删除成功: dataId={}", dataId);
            } else {
                log.warn("[NacosConfigService] 配置删除失败: dataId={}", dataId);
            }
            return result;
        } catch (NacosException e) {
            log.error("[NacosConfigService] 配置删除异常: dataId={}", dataId, e);
            return false;
        }
    }

    /**
     * 获取配置历史版本
     * 注意：Nacos 开源版默认不开放客户端历史版本查询 API，
     * 此方法需通过 Nacos 控制台或 OpenAPI 访问，当前返回提示信息。
     *
     * @param dataId 配置数据 ID
     * @return 历史版本列表（当前实现返回空列表）
     */
    public List<String> getConfigHistory(String dataId) {
        log.warn("[NacosConfigService] Nacos 开源版默认不支持客户端直接查询历史版本，" +
                "请通过 Nacos 控制台或 OpenAPI 查询历史版本: dataId={}", dataId);
        return List.of();
    }
}
