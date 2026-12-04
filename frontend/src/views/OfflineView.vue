<template>
  <div class="offline-view">
    <div class="offline-content">
      <el-icon class="offline-icon" :size="80">
        <Warning />
      </el-icon>
      <h1 class="offline-title">网络连接已断开</h1>
      <p class="offline-desc">您当前处于离线状态，部分功能可能无法使用</p>
      <el-button
        type="primary"
        size="large"
        class="reload-btn"
        @click="handleReload"
      >
        <el-icon><Refresh /></el-icon>
        重新加载
      </el-button>
      <p v-if="isOnline" class="online-hint">
        <el-icon><CircleCheck /></el-icon>
        网络已恢复，正在跳转...
      </p>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'
import { Warning, Refresh, CircleCheck } from '@element-plus/icons-vue'

const router = useRouter()
const isOnline = ref(navigator.onLine)

let onlineTimer: ReturnType<typeof setTimeout> | null = null

function handleReload() {
  window.location.reload()
}

function handleOnline() {
  isOnline.value = true
  // 网络恢复后延迟跳转回首页
  onlineTimer = setTimeout(() => {
    router.push('/')
  }, 2000)
}

function handleOffline() {
  isOnline.value = false
  if (onlineTimer) {
    clearTimeout(onlineTimer)
    onlineTimer = null
  }
}

onMounted(() => {
  window.addEventListener('online', handleOnline)
  window.addEventListener('offline', handleOffline)
})

onUnmounted(() => {
  window.removeEventListener('online', handleOnline)
  window.removeEventListener('offline', handleOffline)
  if (onlineTimer) {
    clearTimeout(onlineTimer)
  }
})
</script>

<style scoped>
.offline-view {
  width: 100vw;
  height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-void, #000000);
  color: var(--text-primary, #ffffff);
}

.offline-content {
  text-align: center;
  padding: 2rem;
}

.offline-icon {
  color: var(--el-color-warning, #e6a23c);
  margin-bottom: 1.5rem;
}

.offline-title {
  font-size: 1.75rem;
  font-weight: 600;
  margin-bottom: 0.75rem;
  color: var(--text-primary, #ffffff);
}

.offline-desc {
  font-size: 1rem;
  color: var(--text-secondary, #a0a0a0);
  margin-bottom: 2rem;
}

.reload-btn {
  padding: 0.75rem 2rem;
  font-size: 1rem;
}

.online-hint {
  margin-top: 1.5rem;
  color: var(--el-color-success, #67c23a);
  font-size: 0.875rem;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 0.5rem;
}
</style>
