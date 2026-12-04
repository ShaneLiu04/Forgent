<template>
  <div class="collaborative-editor">
    <!-- 工具栏：显示在线用户和编辑状态 -->
    <div class="editor-toolbar">
      <div class="online-users">
        <span class="toolbar-label">在线用户:</span>
        <div class="user-avatars">
          <el-tooltip
            v-for="user in onlineUsers"
            :key="user.userId"
            :content="user.userName + (user.isEditing ? ' (正在编辑)' : '')"
            placement="bottom"
          >
            <div class="user-avatar" :style="{ backgroundColor: user.color }">
              {{ user.userName?.charAt(0) || 'U' }}
            </div>
          </el-tooltip>
        </div>
        <el-tag v-if="onlineUsers.length === 0" type="info" size="small">暂无协作者</el-tag>
      </div>
      <div class="editor-status">
        <el-tag :type="connectionStatus === 'connected' ? 'success' : 'danger'" size="small">
          {{ connectionStatus === 'connected' ? '已连接' : connectionStatus === 'connecting' ? '连接中...' : '已断开' }}
        </el-tag>
        <el-tag v-if="pendingChanges > 0" type="warning" size="small" class="pending-tag">
          {{ pendingChanges }} 条未同步
        </el-tag>
      </div>
    </div>

    <!-- 编辑器主体区域 -->
    <div class="editor-container" ref="editorContainer">
      <div id="collab-editor" ref="editorRef" class="editor-content"></div>
      <!-- 其他用户光标渲染层 -->
      <div class="cursor-layer" v-if="connectionStatus === 'connected'">
        <div
          v-for="cursor in remoteCursors"
          :key="cursor.userId"
          class="remote-cursor"
          :style="cursorStyle(cursor)"
        >
          <div class="cursor-caret" :style="{ backgroundColor: cursor.color }"></div>
          <div class="cursor-label" :style="{ backgroundColor: cursor.color }">
            {{ cursor.userName }}
          </div>
        </div>
      </div>
    </div>

    <!-- 底部状态栏 -->
    <div class="editor-footer">
      <span class="word-count">字数: {{ wordCount }}</span>
      <span class="last-edit">最后编辑: {{ lastEditInfo }}</span>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onBeforeUnmount, computed, watch } from 'vue'
import { ElMessage, ElTag, ElTooltip } from 'element-plus'

// Props
interface Props {
  kbId: string
  userId: string
  userName: string
  initialContent?: string
  enabled?: boolean
}

const props = withDefaults(defineProps<Props>(), {
  initialContent: '',
  enabled: true
})

const emit = defineEmits<{
  (e: 'update:content', value: string): void
  (e: 'userJoined', userId: string): void
  (e: 'userLeft', userId: string): void
}>()

// 响应式状态
const connectionStatus = ref<'connecting' | 'connected' | 'disconnected'>('disconnected')
const onlineUsers = ref<any[]>([])
const remoteCursors = ref<any[]>([])
const pendingChanges = ref(0)
const wordCount = ref(0)
const lastEditInfo = ref('')
const editorRef = ref<HTMLElement | null>(null)
const editorContainer = ref<HTMLElement | null>(null)

// 本地编辑器内容（简化实现，实际集成 Yjs 时使用 y-prosemirror 或 y-quill）
const localContent = ref(props.initialContent || '')

// 计算样式
const cursorStyle = (cursor: any) => {
  return {
    left: cursor.position ? cursor.position.x + 'px' : '0px',
    top: cursor.position ? cursor.position.y + 'px' : '0px'
  }
}

// 字数统计
const updateWordCount = () => {
  const text = localContent.value
  wordCount.value = text.length
}

// 连接 WebSocket
let ws: WebSocket | null = null
let reconnectTimer: ReturnType<typeof setTimeout> | null = null
let reconnectAttempts = 0
const MAX_RECONNECT_ATTEMPTS = 5
const RECONNECT_INTERVAL = 3000

const connectWebSocket = () => {
  if (!props.enabled || !props.kbId) return

  const wsUrl = `${window.location.protocol === 'https:' ? 'wss:' : 'ws:'}//${window.location.host}/ws/collab/${props.kbId}`
  connectionStatus.value = 'connecting'

  try {
    ws = new WebSocket(wsUrl)

    ws.onopen = () => {
      connectionStatus.value = 'connected'
      reconnectAttempts = 0
      pendingChanges.value = 0
      ElMessage.success('已连接协作服务器')

      // 发送加入消息
      sendMessage({
        type: 'join',
        kbId: props.kbId,
        userId: props.userId
      })
    }

    ws.onmessage = (event) => {
      try {
        const msg = JSON.parse(event.data)
        handleWebSocketMessage(msg)
      } catch (e) {
        console.error('解析消息失败:', e)
      }
    }

    ws.onclose = () => {
      connectionStatus.value = 'disconnected'
      ElMessage.warning('协作连接已断开')
      attemptReconnect()
    }

    ws.onerror = (error) => {
      console.error('WebSocket 错误:', error)
      connectionStatus.value = 'disconnected'
    }
  } catch (e) {
    console.error('创建 WebSocket 失败:', e)
    connectionStatus.value = 'disconnected'
  }
}

// 发送消息
const sendMessage = (msg: any) => {
  if (ws && ws.readyState === WebSocket.OPEN) {
    ws.send(JSON.stringify(msg))
  } else {
    pendingChanges.value++
    // 本地缓存，恢复后同步
    cacheOfflineMessage(msg)
  }
}

// 离线消息缓存
const offlineMessages: any[] = []
const cacheOfflineMessage = (msg: any) => {
  offlineMessages.push({
    ...msg,
    timestamp: Date.now()
  })
  // 限制缓存大小
  if (offlineMessages.length > 100) {
    offlineMessages.shift()
  }
}

// 重连逻辑
const attemptReconnect = () => {
  if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
    ElMessage.error('协作连接失败，请刷新页面重试')
    return
  }
  reconnectAttempts++
  if (reconnectTimer) clearTimeout(reconnectTimer)
  reconnectTimer = setTimeout(() => {
    console.log(`尝试重连... (${reconnectAttempts}/${MAX_RECONNECT_ATTEMPTS})`)
    connectWebSocket()
  }, RECONNECT_INTERVAL * reconnectAttempts)
}

// 处理接收到的消息
const handleWebSocketMessage = (msg: any) => {
  switch (msg.type) {
    case 'sync':
      // 接收到同步状态
      handleSync(msg.data)
      break
    case 'awareness':
      handleAwareness(msg.data)
      break
    case 'update':
      handleUpdate(msg.data)
      break
    case 'users':
      onlineUsers.value = msg.data || []
      break
    case 'error':
      ElMessage.error(msg.message || '协作错误')
      break
  }
}

// 处理同步消息
const handleSync = (data: string) => {
  if (data) {
    // 解码 Yjs 状态并应用
    console.log('收到同步状态')
  }
}

// 处理 Awareness 消息
const handleAwareness = (data: any) => {
  if (!data) return
  // 更新远程光标位置
  const existing = remoteCursors.value.find(c => c.userId === data.userId)
  if (existing) {
    existing.cursorPosition = data.cursorPosition
    existing.selectionStart = data.selectionStart
    existing.selectionEnd = data.selectionEnd
    existing.state = data.state
  } else if (data.userId !== props.userId) {
    remoteCursors.value.push({
      userId: data.userId,
      userName: data.userName || data.userId,
      color: data.color || '#4ECDC4',
      cursorPosition: data.cursorPosition,
      selectionStart: data.selectionStart,
      selectionEnd: data.selectionEnd,
      state: data.state
    })
  }
}

// 处理增量更新
const handleUpdate = (data: any) => {
  if (!data) return
  // 应用 Yjs 更新
  console.log('收到更新:', data.senderId)
}

// 发送本地更新
const sendUpdate = (update: Uint8Array) => {
  const base64 = btoa(String.fromCharCode(...update))
  sendMessage({
    type: 'update',
    kbId: props.kbId,
    userId: props.userId,
    data: base64
  })
}

// 发送 Awareness 信息
const sendAwareness = (position: number, selectionStart?: number, selectionEnd?: number) => {
  sendMessage({
    type: 'awareness',
    kbId: props.kbId,
    userId: props.userId,
    data: {
      userName: props.userName,
      cursorPosition: position,
      selectionStart: selectionStart ?? position,
      selectionEnd: selectionEnd ?? position,
      state: 'editing'
    }
  })
}

// 生命周期
onMounted(() => {
  if (props.enabled) {
    connectWebSocket()
  }
  updateWordCount()
})

onBeforeUnmount(() => {
  if (ws) {
    sendMessage({
      type: 'leave',
      kbId: props.kbId,
      userId: props.userId
    })
    ws.close()
  }
  if (reconnectTimer) clearTimeout(reconnectTimer)
})

// 监听内容变化
watch(() => props.initialContent, (newVal) => {
  if (newVal !== undefined && newVal !== localContent.value) {
    localContent.value = newVal
    updateWordCount()
  }
})

// 暴露方法
defineExpose({
  getContent: () => localContent.value,
  setContent: (value: string) => {
    localContent.value = value
    updateWordCount()
  }
})
</script>

<style scoped lang="scss">
.collaborative-editor {
  display: flex;
  flex-direction: column;
  height: 100%;
  border: 1px solid #dcdfe6;
  border-radius: 4px;
  overflow: hidden;
  background: #fff;
}

.editor-toolbar {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 8px 16px;
  background: #f5f7fa;
  border-bottom: 1px solid #e4e7ed;
  flex-wrap: wrap;
  gap: 8px;
}

.online-users {
  display: flex;
  align-items: center;
  gap: 8px;
}

.toolbar-label {
  font-size: 14px;
  color: #606266;
}

.user-avatars {
  display: flex;
  gap: 4px;
}

.user-avatar {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  color: white;
  font-size: 12px;
  font-weight: bold;
  cursor: pointer;
  border: 2px solid white;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.2);
}

.editor-status {
  display: flex;
  align-items: center;
  gap: 8px;
}

.pending-tag {
  animation: pulse 1.5s infinite;
}

@keyframes pulse {
  0%, 100% { opacity: 1; }
  50% { opacity: 0.6; }
}

.editor-container {
  flex: 1;
  position: relative;
  overflow: auto;
}

.editor-content {
  min-height: 300px;
  padding: 16px;
  font-size: 14px;
  line-height: 1.6;
  outline: none;
}

.cursor-layer {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  bottom: 0;
  pointer-events: none;
  z-index: 10;
}

.remote-cursor {
  position: absolute;
  transition: all 0.1s ease-out;
}

.cursor-caret {
  width: 2px;
  height: 20px;
}

.cursor-label {
  position: absolute;
  top: -20px;
  left: 0;
  padding: 2px 6px;
  border-radius: 3px;
  color: white;
  font-size: 10px;
  white-space: nowrap;
}

.editor-footer {
  display: flex;
  justify-content: space-between;
  padding: 8px 16px;
  background: #f5f7fa;
  border-top: 1px solid #e4e7ed;
  font-size: 12px;
  color: #909399;
}

.word-count,
.last-edit {
  font-size: 12px;
}
</style>
