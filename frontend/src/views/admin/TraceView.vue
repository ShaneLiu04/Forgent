<template>
  <div class="trace-view page-container">
    <!-- 页头 -->
    <div class="page-header">
      <div>
        <h2 class="page-h2">Trace <span class="gradient-text">追踪</span></h2>
        <p class="page-desc">查看单条消息或 Craft 任务的完整执行链路、MCP 调用与反思日志</p>
      </div>
    </div>

    <div class="trace-grid">
      <!-- 消息 Trace -->
      <div class="trace-panel glass-surface">
        <div class="panel-head">
          <el-icon size="18"><Message /></el-icon>
          <h3 class="panel-title">Message Trace</h3>
        </div>
        <div class="panel-search">
          <el-input-number v-model="messageId" :min="1" placeholder="Message ID" controls-position="right" />
          <el-button type="primary" :icon="Search" :loading="msgLoading" @click="loadMessageTrace"> 查询 </el-button>
        </div>

        <div v-if="messageTrace" v-loading="msgLoading" class="panel-body">
          <!-- Agent Timeline -->
          <div class="trace-section">
            <h4 class="section-title">Agent Timeline</h4>
            <el-timeline v-if="agentTraceList.length">
              <el-timeline-item
                v-for="(item, idx) in agentTraceList"
                :key="idx"
                :type="(item.type as 'primary' | 'success' | 'warning' | 'danger' | 'info' | undefined) || 'primary'"
                :timestamp="item.timestamp || item.time"
              >
                <div class="timeline-card">
                  <div class="timeline-step">{{ item.step || item.agent || 'Step' }}</div>
                  <div class="timeline-content">{{ item.content || JSON.stringify(item) }}</div>
                </div>
              </el-timeline-item>
            </el-timeline>
            <el-empty v-else description="暂无 Agent Trace" />
          </div>

          <!-- MCP Calls -->
          <div class="trace-section">
            <h4 class="section-title">MCP Calls ({{ mcpCalls.length }})</h4>
            <div v-if="mcpCalls.length" class="card-list">
              <div v-for="(call, idx) in mcpCalls" :key="idx" class="info-card">
                <code class="mono">{{ call.tool || call.name || 'unknown' }}</code>
                <pre class="code-block">{{ JSON.stringify(call, null, 2) }}</pre>
              </div>
            </div>
            <el-empty v-else description="暂无 MCP 调用" />
          </div>

          <!-- Reflection Log -->
          <div class="trace-section">
            <h4 class="section-title">Reflection Log ({{ reflectionLog.length }})</h4>
            <div v-if="reflectionLog.length" class="card-list">
              <div v-for="(log, idx) in reflectionLog" :key="idx" class="info-card">
                <div class="timeline-step">{{ log.stage || log.type || 'Reflection' }}</div>
                <div class="timeline-content">{{ log.summary || log.content || JSON.stringify(log) }}</div>
              </div>
            </div>
            <el-empty v-else description="暂无反思日志" />
          </div>

          <!-- Provenance -->
          <div class="trace-section">
            <h4 class="section-title">Provenance</h4>
            <div v-if="provenanceList.length" class="card-list">
              <div v-for="(p, idx) in provenanceList" :key="idx" class="info-card">
                <div class="timeline-step">Sentence {{ p.sentenceIndex }}</div>
                <div class="timeline-content">{{ p.sentence }}</div>
                <div v-if="p.references && p.references.length" class="ref-list">
                  <el-tag
                    v-for="(reference, rIdx) in p.references"
                    :key="rIdx"
                    size="small"
                    type="info"
                    class="ref-tag"
                  >
                    {{ reference.documentName || reference.source || reference.chunkId }} ({{
                      formatScore(reference.score)
                    }})
                  </el-tag>
                </div>
              </div>
            </div>
            <el-empty v-else description="暂无溯源信息" />
          </div>
        </div>
      </div>

      <!-- Craft Trace -->
      <div class="trace-panel glass-surface">
        <div class="panel-head">
          <el-icon size="18"><Share /></el-icon>
          <h3 class="panel-title">Craft Trace</h3>
        </div>
        <div class="panel-search">
          <el-input v-model="craftId" placeholder="Craft ID" clearable class="craft-input" />
          <el-button type="primary" :icon="Search" :loading="craftLoading" @click="loadCraftTrace"> 查询 </el-button>
        </div>

        <div v-if="craftTrace" v-loading="craftLoading" class="panel-body">
          <div class="craft-overview">
            <div class="overview-item">
              <span class="overview-label">Goal</span>
              <span class="overview-value">{{ craftTrace.goal || '—' }}</span>
            </div>
            <div class="overview-item">
              <span class="overview-label">Mode</span>
              <el-tag size="small" type="primary">{{ craftTrace.executionMode || '—' }}</el-tag>
            </div>
            <div class="overview-item">
              <span class="overview-label">Status</span>
              <el-tag :type="statusType(craftTrace.status)" size="small">{{ craftTrace.status || '—' }}</el-tag>
            </div>
          </div>

          <div class="trace-section">
            <h4 class="section-title">Execution Trace</h4>
            <el-steps v-if="craftTrace.trace && craftTrace.trace.length" direction="vertical" :active="-1">
              <el-step v-for="(step, idx) in craftTrace.trace" :key="idx" :title="step.name || step.phase">
                <template #description>
                  <div class="step-desc">{{ step.description || step.content || JSON.stringify(step) }}</div>
                </template>
              </el-step>
            </el-steps>
            <el-empty v-else description="暂无执行 Trace" />
          </div>

          <div class="trace-section">
            <h4 class="section-title">Agents ({{ (craftTrace.agents || []).length }})</h4>
            <div v-if="craftTrace.agents && craftTrace.agents.length" class="card-list">
              <div v-for="(agent, idx) in craftTrace.agents" :key="idx" class="info-card">
                <div class="timeline-step">{{ agent.name || agent.role || 'Agent' }}</div>
                <div class="timeline-content">{{ agent.description || agent.goal || JSON.stringify(agent) }}</div>
              </div>
            </div>
            <el-empty v-else description="暂无 Agent 信息" />
          </div>

          <div class="trace-section">
            <h4 class="section-title">Tools ({{ (craftTrace.tools || []).length }})</h4>
            <div v-if="craftTrace.tools && craftTrace.tools.length" class="card-list">
              <div v-for="(tool, idx) in craftTrace.tools" :key="idx" class="info-card">
                <code class="mono">{{ tool.name || tool.function || JSON.stringify(tool) }}</code>
                <pre class="code-block">{{ JSON.stringify(tool, null, 2) }}</pre>
              </div>
            </div>
            <el-empty v-else description="暂无工具信息" />
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed } from 'vue'
import { ElMessage } from 'element-plus'
import { Search, Message, Share } from '@element-plus/icons-vue'
import { traceApi } from '@/api/trace'

interface TraceNode {
  name?: string
  role?: string
  agent?: string
  step?: string
  phase?: string
  stage?: string
  type?: string
  description?: string
  content?: string
  summary?: string
  timestamp?: string
  time?: string
  goal?: string
  function?: string
  tool?: string
}

interface ProvenanceRef {
  documentName?: string
  source?: string
  chunkId?: string
  score?: number
}

interface ProvenanceItem {
  sentenceIndex?: number
  sentence?: string
  references?: ProvenanceRef[]
}

interface MessageTraceData {
  agentTrace?: TraceNode[]
  mcpCalls?: TraceNode[]
  reflectionLog?: TraceNode[]
  provenance?: ProvenanceItem[]
}

interface CraftTraceData {
  goal?: string
  executionMode?: string
  status?: string
  trace?: TraceNode[]
  agents?: TraceNode[]
  tools?: TraceNode[]
}

const messageId = ref<number | undefined>(undefined)
const craftId = ref('')
const msgLoading = ref(false)
const craftLoading = ref(false)
const messageTrace = ref<MessageTraceData | null>(null)
const craftTrace = ref<CraftTraceData | null>(null)

const agentTraceList = computed(() => messageTrace.value?.agentTrace || [])
const mcpCalls = computed(() => messageTrace.value?.mcpCalls || [])
const reflectionLog = computed(() => messageTrace.value?.reflectionLog || [])
const provenanceList = computed(() => messageTrace.value?.provenance || [])

const statusType = (status?: string) => {
  const s = status?.toLowerCase() || ''
  if (s === 'success' || s === 'completed' || s === 'done') return 'success'
  if (s === 'running' || s === 'pending') return 'warning'
  if (s === 'failed' || s === 'error') return 'danger'
  return 'info'
}

const formatScore = (score?: number) => {
  if (score === undefined || score === null) return '—'
  return Number(score).toFixed(3)
}

const loadMessageTrace = async () => {
  if (!messageId.value) {
    ElMessage.warning('请输入 Message ID')
    return
  }
  msgLoading.value = true
  try {
    messageTrace.value = (await traceApi.getMessageTrace(messageId.value)) as MessageTraceData
  } finally {
    msgLoading.value = false
  }
}

const loadCraftTrace = async () => {
  if (!craftId.value.trim()) {
    ElMessage.warning('请输入 Craft ID')
    return
  }
  craftLoading.value = true
  try {
    craftTrace.value = (await traceApi.getCraftTrace(craftId.value.trim())) as CraftTraceData
  } finally {
    craftLoading.value = false
  }
}
</script>

<style scoped>
.trace-view {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-md);
}

.page-h2 {
  font-size: var(--text-headline);
  font-weight: var(--weight-semibold);
  color: var(--text-primary);
  margin-bottom: 6px;
}

.page-desc {
  font-size: var(--text-caption);
  color: var(--text-tertiary);
}

.trace-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: var(--space-md);
  flex: 1;
  min-height: 0;
}

.trace-panel {
  display: flex;
  flex-direction: column;
  border-radius: var(--radius-md);
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  backdrop-filter: blur(20px) saturate(140%);
  overflow: hidden;
}

.panel-head {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-md);
  border-bottom: 1px solid var(--glass-border);
  color: var(--text-primary);
}

.panel-title {
  font-size: var(--text-callout);
  font-weight: var(--weight-semibold);
  margin: 0;
}

.panel-search {
  display: flex;
  gap: var(--space-sm);
  padding: var(--space-md);
  border-bottom: 1px solid var(--glass-border);
}

.craft-input {
  flex: 1;
}

.panel-body {
  flex: 1;
  overflow-y: auto;
  padding: var(--space-md);
}

.trace-section {
  margin-bottom: var(--space-lg);
}

.section-title {
  font-size: 13px;
  color: var(--text-secondary);
  font-weight: var(--weight-semibold);
  margin-bottom: var(--space-sm);
}

.timeline-card {
  background: var(--glass-bg-hover);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-sm);
  padding: var(--space-sm);
}

.timeline-step {
  font-size: 13px;
  font-weight: var(--weight-semibold);
  color: var(--text-primary);
  margin-bottom: 4px;
}

.timeline-content {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
  word-break: break-word;
}

.card-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-sm);
}

.info-card {
  background: var(--glass-bg-hover);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-sm);
  padding: var(--space-sm);
}

.code-block {
  margin: 8px 0 0;
  padding: 8px;
  background: rgba(0, 0, 0, 0.25);
  border: 1px solid var(--glass-border);
  border-radius: 6px;
  color: var(--text-secondary);
  font-family: var(--font-mono);
  font-size: 11px;
  white-space: pre-wrap;
  word-break: break-word;
}

.ref-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
}

.ref-tag {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.craft-overview {
  display: grid;
  grid-template-columns: 1fr auto auto;
  gap: var(--space-md);
  align-items: center;
  padding: var(--space-sm);
  background: var(--glass-bg-hover);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-sm);
  margin-bottom: var(--space-md);
}

.overview-item {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.overview-label {
  font-size: 11px;
  color: var(--text-tertiary);
  text-transform: uppercase;
  letter-spacing: 0.5px;
}

.overview-value {
  font-size: 13px;
  color: var(--text-primary);
  word-break: break-word;
}

.step-desc {
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
  word-break: break-word;
}

.mono {
  font-family: var(--font-mono);
}

@media (max-width: 1200px) {
  .trace-grid {
    grid-template-columns: 1fr;
  }
}
</style>
