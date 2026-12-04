import type { AgentCraftPlugin, PluginManifest } from './plugin-interface';

/**
 * 前端插件管理器
 * <p>负责插件的注册、钩子调度与生命周期管理。</p>
 */
class PluginManager {
  private plugins: Map<string, AgentCraftPlugin> = new Map();
  private manifests: Map<string, PluginManifest> = new Map();

  /**
   * 注册插件
   * @param id 插件ID
   * @param plugin 插件实例
   */
  registerPlugin(id: string, plugin: AgentCraftPlugin): void {
    if (this.plugins.has(id)) {
      console.warn(`[PluginManager] 插件已存在，跳过注册: ${id}`);
      return;
    }
    plugin.initialize();
    this.plugins.set(id, plugin);
    console.info(`[PluginManager] 插件注册成功: ${id} v${plugin.version}`);
  }

  /**
   * 注销插件
   * @param id 插件ID
   */
  unregisterPlugin(id: string): void {
    const plugin = this.plugins.get(id);
    if (plugin) {
      try {
        plugin.destroy();
      } catch (e) {
        console.error(`[PluginManager] 插件销毁异常: ${id}`, e);
      }
      this.plugins.delete(id);
      console.info(`[PluginManager] 插件注销: ${id}`);
    }
  }

  /**
   * 获取插件实例
   */
  getPlugin(id: string): AgentCraftPlugin | undefined {
    return this.plugins.get(id);
  }

  /**
   * 列出所有插件
   */
  listPlugins(): AgentCraftPlugin[] {
    return Array.from(this.plugins.values());
  }

  /**
   * 执行 BEFORE_CHAT 钩子
   * @returns 是否继续执行（false 则拦截）
   */
  runBeforeChat(query: string, kbIds: number[]): { query: string; kbIds: number[] } | false {
    let result: { query: string; kbIds: number[] } = { query, kbIds };
    for (const plugin of this.plugins.values()) {
      if (plugin.hooks.beforeChat) {
        const hookResult = plugin.hooks.beforeChat(result.query, result.kbIds);
        if (hookResult === false) {
          console.info(`[PluginManager] BEFORE_CHAT 被插件拦截: ${plugin.id}`);
          return false;
        }
        if (hookResult) {
          result = hookResult;
        }
      }
    }
    return result;
  }

  /**
   * 执行 AFTER_CHAT 钩子
   */
  runAfterChat(response: any): any {
    let result = response;
    for (const plugin of this.plugins.values()) {
      if (plugin.hooks.afterChat) {
        result = plugin.hooks.afterChat(result) ?? result;
      }
    }
    return result;
  }

  /**
   * 执行 BEFORE_UPLOAD 钩子
   */
  runBeforeUpload(file: File): File | false {
    let result: File | false = file;
    for (const plugin of this.plugins.values()) {
      if (plugin.hooks.beforeUpload) {
        const hookResult = plugin.hooks.beforeUpload(result as File);
        if (hookResult === false) {
          console.info(`[PluginManager] BEFORE_UPLOAD 被插件拦截: ${plugin.id}`);
          return false;
        }
        if (hookResult) {
          result = hookResult;
        }
      }
    }
    return result;
  }

  /**
   * 执行 AFTER_RENDER 钩子
   */
  runAfterRender(container: HTMLElement): void {
    for (const plugin of this.plugins.values()) {
      if (plugin.hooks.afterRender) {
        try {
          plugin.hooks.afterRender(container);
        } catch (e) {
          console.error(`[PluginManager] AFTER_RENDER 异常: ${plugin.id}`, e);
        }
      }
    }
  }

  /**
   * 保存插件配置到 localStorage
   */
  saveConfig(id: string, config: Record<string, any>): void {
    const key = `agentcraft:plugin:${id}:config`;
    localStorage.setItem(key, JSON.stringify(config));
  }

  /**
   * 读取插件配置
   */
  loadConfig(id: string): Record<string, any> | null {
    const key = `agentcraft:plugin:${id}:config`;
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : null;
  }

  /**
   * 清空所有插件
   */
  clear(): void {
    for (const id of this.plugins.keys()) {
      this.unregisterPlugin(id);
    }
  }
}

export const pluginManager = new PluginManager();
