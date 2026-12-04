<template>
  <el-config-provider :locale="zhCn" :z-index="3000">
    <div class="app-root">
      <FluidBackground />
      <RouterView />

      <!-- 离线状态提示横幅 -->
      <transition name="slide-down">
        <div v-if="isOffline" class="offline-banner">
          <el-icon class="banner-icon"><Warning /></el-icon>
          <span class="banner-text">网络连接已断开，部分功能可能受限</span>
          <button class="banner-link" @click="goOffline">查看详情</button>
        </div>
      </transition>
    </div>
  </el-config-provider>
</template>

<script setup lang="ts">
import { RouterView, useRouter } from 'vue-router'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import FluidBackground from '@/components/liquid/FluidBackground.vue'
import { useNetworkStatus } from '@/utils/offline'
import { Warning } from '@element-plus/icons-vue'

const { isOffline } = useNetworkStatus()
const router = useRouter()

function goOffline() {
  router.push('/offline')
}
</script>

<style>
.app-root {
  width: 100%;
  height: 100%;
  position: relative;
  isolation: isolate;
  background: var(--bg-void);
  color: var(--text-primary);
}

/* 离线横幅样式 */
.offline-banner {
  position: fixed;
  top: 12px;
  left: 50%;
  z-index: 9999;
  display: flex;
  align-items: center;
  gap: 8px;
  height: 36px;
  padding: 0 8px 0 14px;
  transform: translateX(-50%);
  background: var(--bg-elevated);
  -webkit-backdrop-filter: var(--material-blur);
  backdrop-filter: var(--material-blur);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-pill);
  box-shadow: var(--shadow-lg);
  color: var(--text-primary);
  font-size: 13px;
}

.banner-icon {
  color: var(--warning);
}

.banner-link {
  height: 24px;
  padding: 0 10px;
  border: none;
  border-radius: var(--radius-pill);
  background: var(--glass-bg-active);
  color: var(--text-primary);
  font: inherit;
  font-size: 12px;
  cursor: pointer;
}

.banner-text {
  font-weight: 500;
}

/* 滑入滑出动画 */
.slide-down-enter-active,
.slide-down-leave-active {
  transition: transform 0.3s ease, opacity 0.3s ease;
}

.slide-down-enter-from,
.slide-down-leave-to {
  transform: translate(-50%, -12px);
  opacity: 0;
}
</style>
