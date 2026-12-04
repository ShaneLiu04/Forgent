package com.simon.agentcraft.plugin;

import java.util.Map;

/**
 * 插件接口（SPI）
 * <p>所有后端插件必须实现此接口，支持通过 ServiceLoader 或动态 JAR 加载。</p>
 */
public interface PluginInterface {

    /**
     * 获取插件名称
     *
     * @return 全局唯一的插件名称
     */
    String getName();

    /**
     * 获取插件版本
     *
     * @return 版本号，如 1.0.0
     */
    String getVersion();

    /**
     * 获取插件类型
     *
     * @return 插件类型枚举
     */
    PluginType getType();

    /**
     * 初始化插件
     *
     * @throws Exception 初始化失败时抛出异常
     */
    void initialize() throws Exception;

    /**
     * 执行插件逻辑
     *
     * @param context 执行上下文，由调用方传入
     * @return 执行结果
     * @throws Exception 执行失败时抛出异常
     */
    Object execute(Map<String, Object> context) throws Exception;

    /**
     * 销毁插件，释放资源
     */
    void destroy();
}
