<template>
  <div class="service-card">
    <div class="service-header">
      <span class="service-name">{{ service.name }}</span>
      <span class="badge" :class="badgeClass">{{ stateText }}</span>
    </div>
    <div class="service-body">
      <div class="info-row">
        <span class="label">状态</span>
        <span class="value">{{ service.state }}</span>
      </div>
      <div v-if="service.health" class="info-row">
        <span class="label">健康</span>
        <span class="value">{{ service.health }}</span>
      </div>
      <div v-if="service.ports.length" class="info-row">
        <span class="label">端口</span>
        <span class="value ports">{{ service.ports.join(', ') }}</span>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import type { ComposeService } from '../../main/types'

const props = defineProps<{ service: ComposeService }>()

const stateText = computed(() => {
  if (props.service.state === 'running') return '运行中'
  if (props.service.state === 'exited') return '已退出'
  if (props.service.state === 'starting') return '启动中'
  return props.service.state
})

const badgeClass = computed(() => {
  if (props.service.state === 'running') return 'badge-running'
  if (props.service.state === 'exited') return 'badge-error'
  return 'badge-stopped'
})
</script>

<style scoped>
.service-card {
  background-color: var(--bg);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  padding: 14px;
  transition: background-color 0.2s;
}

.service-card:hover {
  background-color: rgba(30, 41, 59, 0.8);
}

.service-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.service-name {
  font-weight: 600;
  font-size: 14px;
}

.service-body {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.info-row {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
}

.label {
  color: var(--text-muted);
}

.value {
  color: var(--text);
}

.ports {
  max-width: 120px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
