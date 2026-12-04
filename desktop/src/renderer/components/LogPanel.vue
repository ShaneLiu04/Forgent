<template>
  <div ref="panel" class="log-panel">
    <div v-for="(line, idx) in logs" :key="idx" class="log-line">
      <span class="log-text">{{ line }}</span>
    </div>
    <div v-if="logs.length === 0" class="log-placeholder">
      暂无日志，启动服务后将在此显示 Docker Compose 输出。
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, watch, nextTick } from 'vue'

const props = defineProps<{ logs: string[] }>()
const panel = ref<HTMLElement | null>(null)

watch(
  () => props.logs.length,
  () => {
    nextTick(() => {
      if (panel.value) {
        panel.value.scrollTop = panel.value.scrollHeight
      }
    })
  }
)
</script>

<style scoped>
.log-panel {
  flex: 1;
  padding: 12px 16px;
  overflow-y: auto;
  font-family: 'Consolas', 'Monaco', 'Courier New', monospace;
  font-size: 12px;
  line-height: 1.6;
  background-color: #020617;
}

.log-line {
  color: #e2e8f0;
  white-space: pre-wrap;
  word-break: break-all;
}

.log-line + .log-line {
  margin-top: 2px;
}

.log-placeholder {
  color: var(--text-muted);
  text-align: center;
  padding-top: 40px;
}
</style>
