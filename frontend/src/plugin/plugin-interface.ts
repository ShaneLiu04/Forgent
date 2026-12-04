/**
 * 前端插件接口定义
 * 所有 AgentCraft-Claw 前端插件必须实现此接口
 */

export interface PluginHooks {
  /** 问答发送前 */
  beforeChat?: (query: string, kbIds: number[]) => { query: string; kbIds: number[] } | false;
  /** 问答返回后 */
  afterChat?: (response: any) => any;
  /** 文件上传前 */
  beforeUpload?: (file: File) => File | false;
  /** 页面渲染后 */
  afterRender?: (container: HTMLElement) => void;
}

export interface AgentCraftPlugin {
  /** 插件唯一标识 */
  id: string;
  /** 插件名称 */
  name: string;
  /** 插件版本 */
  version: string;
  /** 插件钩子 */
  hooks: PluginHooks;
  /** 初始化 */
  initialize(): void;
  /** 销毁 */
  destroy(): void;
}

export interface PluginManifest {
  id: string;
  name: string;
  version: string;
  description: string;
  author: string;
  entry: string; // JS 入口文件 URL
  css?: string[]; // 可选 CSS 文件列表
  config?: Record<string, any>; // 默认配置
}
