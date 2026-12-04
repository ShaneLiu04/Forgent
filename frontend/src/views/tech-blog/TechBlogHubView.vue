<template>
  <div class="page-container">
    <FluidBackground />
    <div class="content-wrapper">
      <h1 class="gradient-text page-title">Tech Blog Hub</h1>
      <p class="page-subtitle">一句话指令，自动抓取 AI 大厂技术博客并构建个人离线知识库</p>

      <LiquidCard class="command-card" variant="thick">
        <el-form :model="form" label-position="top" @submit.prevent="startCrawl">
          <el-form-item label="自然语言指令">
            <LiquidInput
              v-model="form.query"
              type="textarea"
              :rows="2"
              placeholder="例如：帮我抓 Anthropic 近期 10 篇"
            />
          </el-form-item>
          <el-form-item label="来源厂商">
            <el-checkbox-group v-model="form.sources">
              <el-checkbox-button label="anthropic">Anthropic</el-checkbox-button>
              <el-checkbox-button label="openai">OpenAI</el-checkbox-button>
              <el-checkbox-button label="google_deepmind">Google DeepMind</el-checkbox-button>
              <el-checkbox-button label="meta_ai">Meta AI</el-checkbox-button>
            </el-checkbox-group>
          </el-form-item>
          <el-row :gutter="16">
            <el-col :span="8">
              <el-form-item label="数量上限">
                <el-input-number v-model="form.maxArticles" :min="1" :max="50" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="起始日期">
                <el-date-picker v-model="form.since" type="date" value-format="YYYY-MM-DD" />
              </el-form-item>
            </el-col>
            <el-col :span="8">
              <el-form-item label="结束日期">
                <el-date-picker v-model="form.until" type="date" value-format="YYYY-MM-DD" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item>
            <LiquidButton type="primary" :loading="running" @click="startCrawl">
              {{ running ? '抓取中...' : '开始抓取' }}
            </LiquidButton>
          </el-form-item>
        </el-form>
      </LiquidCard>

      <LiquidCard v-if="taskId" class="status-card" variant="thin">
        <h3>任务状态</h3>
        <div class="status-line">
          <span class="status-id">{{ taskId }}</span>
          <el-tag :type="statusType">{{ statusText }}</el-tag>
        </div>
        <div class="log-panel">
          <div v-for="(log, idx) in logs" :key="idx" class="log-item">
            <span class="log-time">{{ log.time }}</span>
            <span class="log-event">{{ log.event }}</span>
            <span class="log-detail">{{ log.detail }}</span>
          </div>
        </div>
      </LiquidCard>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, computed } from 'vue'
import { ElMessage } from 'element-plus'
import FluidBackground from '@/components/liquid/FluidBackground.vue'
import LiquidCard from '@/components/liquid/LiquidCard.vue'
import LiquidInput from '@/components/liquid/LiquidInput.vue'
import LiquidButton from '@/components/liquid/LiquidButton.vue'
import { techBlogApi } from '@/api/techBlog'

const form = reactive({
  query: '帮我抓 Anthropic 近期 10 篇',
  sources: ['anthropic'],
  maxArticles: 10,
  since: '',
  until: '',
})

const running = ref(false)
const taskId = ref('')
const status = ref('planned')
const logs = ref<{ time: string; event: string; detail: string }[]>([])

const statusText = computed(() => status.value)
const statusType = computed(() => {
  if (status.value === 'completed') return 'success'
  if (status.value === 'failed') return 'danger'
  return 'primary'
})

const startCrawl = async () => {
  if (form.sources.length === 0) {
    ElMessage.warning('请至少选择一个来源厂商')
    return
  }
  running.value = true
  logs.value = []
  try {
    const res = await techBlogApi.crawl({
      query: form.query,
      sources: form.sources,
      maxArticles: form.maxArticles,
      since: form.since || undefined,
      until: form.until || undefined,
    })
    taskId.value = res.taskId
    status.value = res.status
    connectSSE(res.taskId)
  } catch (e: any) {
    ElMessage.error(e.message || '启动失败')
    running.value = false
  }
}

const connectSSE = (id: string) => {
  const es = techBlogApi.streamCrawl(id)
  es.addEventListener('plan', (e: MessageEvent) => addLog('plan', e.data))
  es.addEventListener('step', (e: MessageEvent) => {
    const data = JSON.parse(e.data)
    status.value = data.status
    addLog('step', `${data.step}: ${data.detail || ''}`)
  })
  es.addEventListener('agent', (e: MessageEvent) => addLog('agent', e.data))
  es.addEventListener('review', (e: MessageEvent) => addLog('review', e.data))
  es.addEventListener('done', (e: MessageEvent) => {
    const data = JSON.parse(e.data)
    status.value = data.status
    addLog('done', JSON.stringify(data.summary))
    running.value = false
    es.close()
  })
  es.addEventListener('error', () => {
    running.value = false
    es.close()
  })
}

const addLog = (event: string, detail: string) => {
  logs.value.push({
    time: new Date().toLocaleTimeString(),
    event,
    detail: detail.length > 200 ? detail.slice(0, 200) + '...' : detail,
  })
}
</script>

<style scoped>
.content-wrapper {
  position: relative;
  z-index: 1;
  max-width: 900px;
  margin: 0 auto;
  padding: 2rem;
}
.page-title {
  font-size: 2.5rem;
  margin-bottom: 0.5rem;
}
.page-subtitle {
  color: var(--text-secondary);
  margin-bottom: 2rem;
}
.command-card {
  margin-bottom: 1.5rem;
}
.status-line {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 1rem;
}
.status-id {
  font-family: monospace;
  color: var(--text-secondary);
}
.log-panel {
  max-height: 300px;
  overflow-y: auto;
  background: rgba(0, 0, 0, 0.2);
  border-radius: 12px;
  padding: 0.75rem;
}
.log-item {
  display: flex;
  gap: 0.75rem;
  font-size: 0.85rem;
  margin-bottom: 0.4rem;
}
.log-time {
  color: var(--text-secondary);
  white-space: nowrap;
}
.log-event {
  color: var(--brand-blue);
  min-width: 60px;
}
.log-detail {
  color: var(--text);
  word-break: break-all;
}
</style>
