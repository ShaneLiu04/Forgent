/**
 * Yjs WebSocket 提供者 - 封装 Yjs 连接管理与消息处理
 * 支持连接断开重连、离线编辑缓存、状态同步
 *
 * 依赖安装: npm install yjs y-prosemirror y-quill y-websocket
 */
import * as Y from 'yjs'
import { Awareness } from 'y-protocols/awareness'

// 连接配置
interface YjsProviderConfig {
  kbId: string
  userId: string
  userName: string
  color?: string
  wsUrl?: string
  reconnectInterval?: number
  maxReconnectAttempts?: number
  offlineCacheKey?: string
}

// 连接状态
type ConnectionState = 'disconnected' | 'connecting' | 'connected' | 'synced'

export class YjsProvider {
  private doc: Y.Doc
  private awareness: Awareness
  private ws: WebSocket | null = null
  private config: Required<YjsProviderConfig>
  private state: ConnectionState = 'disconnected'
  private reconnectAttempts = 0
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null
  private offlineUpdates: Uint8Array[] = []
  private stateListeners: ((state: ConnectionState) => void)[] = []
  private errorListeners: ((error: Error) => void)[] = []

  constructor(config: YjsProviderConfig) {
    this.config = {
      color: this.generateColor(config.userId),
      wsUrl: `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws/collab`,
      reconnectInterval: 3000,
      maxReconnectAttempts: 5,
      offlineCacheKey: `yjs:offline:${config.kbId}`,
      ...config
    }

    // 创建 Yjs 文档
    this.doc = new Y.Doc()
    this.awareness = new Awareness(this.doc)

    // 设置本地用户信息
    this.awareness.setLocalState({
      userId: this.config.userId,
      userName: this.config.userName,
      color: this.config.color,
      cursorPosition: null,
      selectionStart: null,
      selectionEnd: null
    })

    // 监听文档更新
    this.doc.on('update', (update: Uint8Array, origin: any) => {
      if (origin !== this) {
        this.handleLocalUpdate(update)
      }
    })

    // 加载离线缓存
    this.loadOfflineCache()
  }

  /**
   * 建立 WebSocket 连接
   */
  connect(): void {
    if (this.ws?.readyState === WebSocket.OPEN) {
      return
    }

    this.setState('connecting')
    const url = `${this.config.wsUrl}/${this.config.kbId}`

    try {
      this.ws = new WebSocket(url)

      this.ws.onopen = () => {
        this.reconnectAttempts = 0
        this.setState('connected')
        // 发送同步请求
        this.sendSync()
        // 发送离线缓存的更新
        this.flushOfflineCache()
      }

      this.ws.onmessage = (event) => {
        this.handleMessage(event.data)
      }

      this.ws.onclose = () => {
        this.setState('disconnected')
        this.attemptReconnect()
      }

      this.ws.onerror = (error) => {
        console.error('Yjs WebSocket 错误:', error)
        this.emitError(new Error('WebSocket 连接错误'))
      }
    } catch (e) {
      this.setState('disconnected')
      this.emitError(e as Error)
    }
  }

  /**
   * 断开连接
   */
  disconnect(): void {
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer)
      this.reconnectTimer = null
    }
    if (this.ws) {
      this.ws.close()
      this.ws = null
    }
    this.setState('disconnected')
  }

  /**
   * 获取 Yjs 文档
   */
  getDoc(): Y.Doc {
    return this.doc
  }

  /**
   * 获取 Awareness 实例
   */
  getAwareness(): Awareness {
    return this.awareness
  }

  /**
   * 获取连接状态
   */
  getState(): ConnectionState {
    return this.state
  }

  /**
   * 监听状态变化
   */
  onStateChange(listener: (state: ConnectionState) => void): () => void {
    this.stateListeners.push(listener)
    return () => {
      this.stateListeners = this.stateListeners.filter(l => l !== listener)
    }
  }

  /**
   * 监听错误
   */
  onError(listener: (error: Error) => void): () => void {
    this.errorListeners.push(listener)
    return () => {
      this.errorListeners = this.errorListeners.filter(l => l !== listener)
    }
  }

  /**
   * 更新本地光标位置
   */
  updateCursorPosition(position: number, selectionStart?: number, selectionEnd?: number): void {
    const localState = this.awareness.getLocalState() || {}
    this.awareness.setLocalState({
      ...localState,
      cursorPosition: position,
      selectionStart: selectionStart ?? position,
      selectionEnd: selectionEnd ?? position,
      timestamp: Date.now()
    })
    // 发送 Awareness 消息
    this.sendAwareness()
  }

  /**
   * 获取在线用户列表
   */
  getOnlineUsers(): Array<{ userId: string; userName: string; color: string }> {
    const users: Array<{ userId: string; userName: string; color: string }> = []
    this.awareness.getStates().forEach((state: Record<string, any>, clientId: number) => {
      if (state && state.userId && state.userId !== this.config.userId) {
        users.push({
          userId: state.userId,
          userName: state.userName || 'Unknown',
          color: state.color || '#999'
        })
      }
    })
    return users
  }

  // 内部方法：发送消息
  private sendMessage(type: string, data: any): void {
    if (this.ws?.readyState === WebSocket.OPEN) {
      this.ws.send(JSON.stringify({
        type,
        kbId: this.config.kbId,
        userId: this.config.userId,
        ...data
      }))
    }
  }

  // 发送同步请求
  private sendSync(): void {
    this.sendMessage('sync', {})
  }

  // 发送 Awareness 更新
  private sendAwareness(): void {
    const state = this.awareness.getLocalState()
    if (state) {
      this.sendMessage('awareness', { data: state })
    }
  }

  // 处理本地文档更新
  private handleLocalUpdate(update: Uint8Array): void {
    const base64 = this.uint8ArrayToBase64(update)
    if (this.ws?.readyState === WebSocket.OPEN) {
      this.sendMessage('update', { data: base64 })
    } else {
      // 离线缓存
      this.offlineUpdates.push(update)
      this.saveOfflineCache()
    }
  }

  // 处理接收到的消息
  private handleMessage(data: string): void {
    try {
      const msg = JSON.parse(data)
      switch (msg.type) {
        case 'sync':
          this.applySync(msg.data)
          break
        case 'awareness':
          this.applyAwareness(msg.data)
          break
        case 'update':
          this.applyUpdate(msg.data)
          break
      }
    } catch (e) {
      console.error('处理消息失败:', e)
    }
  }

  // 应用同步状态
  private applySync(base64Data: string): void {
    if (!base64Data) return
    try {
      const update = this.base64ToUint8Array(base64Data)
      Y.applyUpdate(this.doc, update, this)
      this.setState('synced')
    } catch (e) {
      console.error('应用同步状态失败:', e)
    }
  }

  // 应用 Awareness 更新
  private applyAwareness(data: any): void {
    if (!data || data.userId === this.config.userId) return
    // 更新远程用户状态到 Awareness
    const clientId = data.userId as number
    this.awareness.states.set(clientId, data)
    this.awareness.emit('change', [{
      added: [],
      updated: [clientId],
      removed: []
    }], 'remote')
  }

  // 应用增量更新
  private applyUpdate(data: any): void {
    if (!data || data.senderId === this.config.userId) return
    try {
      const update = this.base64ToUint8Array(data.data)
      Y.applyUpdate(this.doc, update, this)
    } catch (e) {
      console.error('应用更新失败:', e)
    }
  }

  // 重连逻辑
  private attemptReconnect(): void {
    if (this.reconnectAttempts >= this.config.maxReconnectAttempts) {
      this.emitError(new Error('已达到最大重连次数'))
      return
    }
    this.reconnectAttempts++
    this.reconnectTimer = setTimeout(() => {
      console.log(`Yjs 重连中... (${this.reconnectAttempts}/${this.config.maxReconnectAttempts})`)
      this.connect()
    }, this.config.reconnectInterval * this.reconnectAttempts)
  }

  // 离线缓存
  private loadOfflineCache(): void {
    try {
      const cached = localStorage.getItem(this.config.offlineCacheKey)
      if (cached) {
        const items = JSON.parse(cached) as string[]
        this.offlineUpdates = items.map(b64 => this.base64ToUint8Array(b64))
      }
    } catch (e) {
      console.warn('加载离线缓存失败:', e)
    }
  }

  private saveOfflineCache(): void {
    try {
      const items = this.offlineUpdates.map(u => this.uint8ArrayToBase64(u))
      localStorage.setItem(this.config.offlineCacheKey, JSON.stringify(items))
    } catch (e) {
      console.warn('保存离线缓存失败:', e)
    }
  }

  private flushOfflineCache(): void {
    if (this.offlineUpdates.length === 0) return
    console.log(`同步离线缓存: ${this.offlineUpdates.length} 条更新`)
    this.offlineUpdates.forEach(update => {
      const base64 = this.uint8ArrayToBase64(update)
      this.sendMessage('update', { data: base64 })
    })
    this.offlineUpdates = []
    localStorage.removeItem(this.config.offlineCacheKey)
  }

  // 状态管理
  private setState(newState: ConnectionState): void {
    if (this.state !== newState) {
      this.state = newState
      this.stateListeners.forEach(l => l(newState))
    }
  }

  private emitError(error: Error): void {
    this.errorListeners.forEach(l => l(error))
  }

  // 辅助方法
  private uint8ArrayToBase64(uint8Array: Uint8Array): string {
    let binary = ''
    const len = uint8Array.byteLength
    for (let i = 0; i < len; i++) {
      binary += String.fromCharCode(uint8Array[i]!)
    }
    return btoa(binary)
  }

  private base64ToUint8Array(base64: string): Uint8Array {
    const binary = atob(base64)
    const len = binary.length
    const bytes = new Uint8Array(len)
    for (let i = 0; i < len; i++) {
      bytes[i] = binary.charCodeAt(i)
    }
    return bytes
  }

  private generateColor(userId: string): string {
    const colors = [
      '#FF6B6B', '#4ECDC4', '#45B7D1', '#96CEB4', '#FFEAA7',
      '#DDA0DD', '#98D8C8', '#F7DC6F', '#BB8FCE', '#85C1E9'
    ]
    let hash = 0
    for (let i = 0; i < userId.length; i++) {
      hash = ((hash << 5) - hash) + userId.charCodeAt(i)
      hash = hash & hash
    }
    return colors[Math.abs(hash) % colors.length] ?? '#888888'
  }
}

/**
 * 创建 Yjs Provider 的工厂函数
 */
export function createYjsProvider(config: YjsProviderConfig): YjsProvider {
  return new YjsProvider(config)
}

/**
 * 检查浏览器是否支持 WebSocket
 */
export function isWebSocketSupported(): boolean {
  return typeof WebSocket !== 'undefined'
}

/**
 * 获取离线编辑缓存大小
 */
export function getOfflineCacheSize(kbId: string): number {
  try {
    const key = `yjs:offline:${kbId}`
    const cached = localStorage.getItem(key)
    if (cached) {
      return JSON.parse(cached).length
    }
  } catch (e) {
    console.warn('读取缓存大小失败:', e)
  }
  return 0
}

/**
 * 清除离线编辑缓存
 */
export function clearOfflineCache(kbId: string): void {
  localStorage.removeItem(`yjs:offline:${kbId}`)
}
