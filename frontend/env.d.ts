/// <reference types="vite/client" />

interface ImportMetaEnv {
  /** 'true' 时启用前端演示模式（本地模拟数据，不连接后端） */
  readonly VITE_DEMO?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
