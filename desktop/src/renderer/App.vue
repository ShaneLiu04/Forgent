<template>
  <div class="app-container">
    <header class="app-header">
      <div class="brand">
        <span class="logo">🦅</span>
        <div>
          <h1>AgentCraft-Claw</h1>
          <p class="subtitle">本地智能知识系统 · Docker 桌面控制台</p>
        </div>
      </div>
      <div class="actions">
        <span class="status-dot" :class="statusClass"></span>
        <span class="status-text">{{ statusText }}</span>
        <button class="btn btn-secondary" :disabled="busy" @click="refreshServices">
          刷新
        </button>
        <button class="btn btn-primary" :disabled="busy || !dockerReady" @click="start">
          {{ isRunning ? '运行中' : '启动' }}
        </button>
        <button class="btn btn-danger" :disabled="busy" @click="stop">
          停止
        </button>
        <button class="btn btn-secondary" @click="openEnvWizard">
          环境配置
        </button>
        <button class="btn btn-secondary" :disabled="!isRunning" @click="openFrontend">
          打开前端
        </button>
      </div>
    </header>

    <div v-if="dockerAlert" class="alert" :class="dockerAlert.type">
      <span>{{ dockerAlert.message }}</span>
      <button v-if="!dockerReady" class="btn btn-secondary" @click="openDockerInstall">
        下载 Docker Desktop
      </button>
    </div>

    <main class="app-body">
      <section class="services-section">
        <h2>服务状态</h2>
        <div class="services-grid">
          <ServiceCard
            v-for="service in services"
            :key="service.name"
            :service="service"
          />
          <div v-if="services.length === 0" class="empty">
            尚未启动服务，点击右上角「启动」开始本地部署。
          </div>
        </div>
      </section>

      <section class="logs-section">
        <div class="logs-header">
          <h2>实时日志</h2>
          <button class="btn btn-secondary" @click="clearLogs">清空</button>
        </div>
        <LogPanel :logs="logs" />
      </section>
    </main>

    <EnvWizard v-model:visible="envVisible" @saved="onEnvSaved" />
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted } from 'vue'
import ServiceCard from './components/ServiceCard.vue'
import LogPanel from './components/LogPanel.vue'
import EnvWizard from './components/EnvWizard.vue'
import type { ComposeService, DockerStatus } from '../main/types'

const services = ref<ComposeService[]>([])
const logs = ref<string[]>([])
const dockerStatus = ref<DockerStatus | null>(null)
const isRunning = ref(false)
const busy = ref(false)
const envVisible = ref(false)

const dockerReady = computed(
  () => dockerStatus.value?.available && dockerStatus.value?.composeAvailable
)

const statusClass = computed(() => {
  if (!dockerReady.value) return 'status-error'
  return isRunning.value ? 'status-running' : 'status-stopped'
})

const statusText = computed(() => {
  if (!dockerReady.value) return 'Docker 未就绪'
  return isRunning.value ? '运行中' : '已停止'
})

const dockerAlert = computed(() => {
  if (!dockerStatus.value) return null
  if (!dockerStatus.value.available) {
    return {
      type: 'alert-error',
      message: `未检测到 Docker：${dockerStatus.value.error || '请安装 Docker Desktop 并确保守护进程正在运行。'}`,
    }
  }
  if (!dockerStatus.value.composeAvailable) {
    return {
      type: 'alert-warning',
      message: '已安装 Docker，但未检测到 docker compose 插件。',
    }
  }
  return null
})

let unlistenLog: (() => void) | null = null
let unlistenStatus: (() => void) | null = null

async function checkDocker(): Promise<void> {
  dockerStatus.value = await window.electronAPI.checkDocker()
}

async function refreshServices(): Promise<void> {
  busy.value = true
  try {
    services.value = await window.electronAPI.getServices()
    isRunning.value = services.value.some((s) => s.state === 'running')
  } finally {
    busy.value = false
  }
}

async function start(): Promise<void> {
  busy.value = true
  logs.value = []
  try {
    await window.electronAPI.composeUp()
    await refreshServices()
  } finally {
    busy.value = false
  }
}

async function stop(): Promise<void> {
  busy.value = true
  try {
    await window.electronAPI.composeDown()
    services.value = []
    isRunning.value = false
  } finally {
    busy.value = false
  }
}

function clearLogs(): void {
  logs.value = []
}

function openFrontend(): void {
  void window.electronAPI.openFrontend()
}

function openDockerInstall(): void {
  void window.electronAPI.openDockerInstall()
}

function openEnvWizard(): void {
  envVisible.value = true
}

async function onEnvSaved(): Promise<void> {
  if (isRunning.value) {
    await stop()
  }
  await start()
}

onMounted(async () => {
  await checkDocker()
  await refreshServices()

  unlistenLog = window.electronAPI.onLog((line) => {
    logs.value.push(line)
    if (logs.value.length > 500) {
      logs.value.shift()
    }
  })

  unlistenStatus = window.electronAPI.onStatus((state) => {
    if (state.services) services.value = state.services
    if (state.isRunning !== undefined) isRunning.value = state.isRunning
  })
})

onUnmounted(() => {
  unlistenLog?.()
  unlistenStatus?.()
})
</script>

<style scoped>
.app-container {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.app-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 16px 24px;
  background-color: var(--panel);
  border-bottom: 1px solid var(--border);
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
}

.logo {
  font-size: 32px;
}

h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 700;
}

.subtitle {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--text-muted);
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.status-dot {
  width: 10px;
  height: 10px;
  border-radius: 50%;
}

.status-running {
  background-color: var(--success);
  box-shadow: 0 0 6px var(--success);
}

.status-stopped {
  background-color: var(--text-muted);
}

.status-error {
  background-color: var(--danger);
  box-shadow: 0 0 6px var(--danger);
}

.status-text {
  font-size: 13px;
  color: var(--text-muted);
  margin-right: 8px;
}

.alert {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 24px;
  margin: 16px 24px 0;
  border-radius: var(--radius);
  font-size: 13px;
}

.alert-error {
  background-color: rgba(239, 68, 68, 0.15);
  color: #fecaca;
}

.alert-warning {
  background-color: rgba(245, 158, 11, 0.15);
  color: #fde68a;
}

.app-body {
  flex: 1;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 16px;
  padding: 16px 24px 24px;
  min-height: 0;
  overflow: hidden;
}

.services-section,
.logs-section {
  background-color: var(--panel);
  border-radius: var(--radius);
  border: 1px solid var(--border);
  display: flex;
  flex-direction: column;
  min-height: 0;
  overflow: hidden;
}

.services-section h2,
.logs-header h2 {
  margin: 0;
  padding: 16px;
  font-size: 14px;
  font-weight: 600;
  border-bottom: 1px solid var(--border);
}

.services-grid {
  flex: 1;
  padding: 16px;
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(220px, 1fr));
  gap: 12px;
  overflow-y: auto;
}

.empty {
  grid-column: 1 / -1;
  color: var(--text-muted);
  font-size: 13px;
  text-align: center;
  padding: 40px 0;
}

.logs-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-right: 12px;
  border-bottom: 1px solid var(--border);
}

@media (max-width: 1100px) {
  .app-body {
    grid-template-columns: 1fr;
    grid-template-rows: 1fr 1fr;
  }
}
</style>
