import type { PluginManifest, AgentCraftPlugin } from './plugin-interface';
import { pluginManager } from './plugin-manager';

/**
 * 插件加载器
 * <p>从后端 API 获取插件列表并动态加载 JS 插件文件。</p>
 */

const PLUGIN_LIST_URL = '/api/admin/plugins';

/**
 * 从后端获取插件列表
 */
export async function fetchPluginManifests(): Promise<PluginManifest[]> {
  try {
    const response = await fetch(PLUGIN_LIST_URL, {
      credentials: 'same-origin',
      headers: { 'Content-Type': 'application/json' }
    });
    if (!response.ok) return [];
    const data = await response.json();
    // 后端 PluginMetadata 列表 -> 前端 PluginManifest
    return (data.data || []).map((item: any) => ({
      id: item.name,
      name: item.name,
      version: item.version,
      description: `${item.type} 插件`,
      author: 'AgentCraft',
      entry: `/plugins/${item.name}/index.js`,
      config: pluginManager.loadConfig(item.name) || {}
    } as PluginManifest));
  } catch (e) {
    console.error('[PluginLoader] 获取插件列表失败:', e);
    return [];
  }
}

/**
 * 动态加载 JS 插件文件
 */
export async function loadPluginScript(manifest: PluginManifest): Promise<any> {
  try {
    // 加载 CSS
    if (manifest.css && manifest.css.length) {
      for (const cssUrl of manifest.css) {
        await loadCss(cssUrl);
      }
    }
    // 动态 import ES Module
    const module = await import(/* @vite-ignore */ manifest.entry);
    return module.default || module;
  } catch (e) {
    console.error(`[PluginLoader] 加载插件脚本失败: ${manifest.id}`, e);
    throw e;
  }
}

/**
 * 加载 CSS 文件
 */
function loadCss(url: string): Promise<void> {
  return new Promise((resolve, reject) => {
    const link = document.createElement('link');
    link.rel = 'stylesheet';
    link.href = url;
    link.onload = () => resolve();
    link.onerror = () => reject(new Error(`CSS 加载失败: ${url}`));
    document.head.appendChild(link);
  });
}

/**
 * 初始化所有插件
 */
export async function initPlugins(): Promise<void> {
  const manifests = await fetchPluginManifests();
  for (const manifest of manifests) {
    try {
      const PluginClass = await loadPluginScript(manifest);
      if (typeof PluginClass !== 'function') {
        console.warn(`[PluginLoader] 插件 ${manifest.id} 未导出有效构造函数`);
        continue;
      }
      const instance: AgentCraftPlugin = new PluginClass(manifest.config || {});
      pluginManager.registerPlugin(manifest.id, instance);
    } catch (e) {
      console.error(`[PluginLoader] 初始化插件失败: ${manifest.id}`, e);
    }
  }
}

/**
 * 卸载插件
 */
export function unloadPlugin(id: string): void {
  pluginManager.unregisterPlugin(id);
  // 清理 localStorage 配置
  localStorage.removeItem(`agentcraft:plugin:${id}:config`);
}
