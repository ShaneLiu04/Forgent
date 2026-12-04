<template>
  <div class="mcp-page page-container">
    <!-- 页头 -->
    <div class="mcp-header">
      <div>
        <h2 class="page-h2">MCP <span class="gradient-text">工具控制台</span></h2>
        <p class="page-desc">管理 Agent 可调用的外部工具集成，监控调用状态与性能</p>
      </div>
      <div class="header-actions">
        <el-button :icon="Refresh" :loading="loading" circle @click="loadStats" />
        <el-tag type="success" effect="light" size="large">
          <span class="online-dot"></span>
          {{ enabledCount }} 个工具已启用
        </el-tag>
      </div>
    </div>

    <!-- 工具卡片 — 玻璃材质，悬停发光 -->
    <div v-loading="loading" class="tools-grid">
      <div
        v-for="(tool, idx) in tools"
        :key="tool.toolName"
        class="tool-card"
        :class="{ enabled: tool.enabled, disabled: !tool.enabled }"
        :style="{ 'animation-delay': `${idx * 0.1}s` }"
      >
        <!-- 顶部 -->
        <div class="tool-header">
          <div class="tool-icon" :style="{ background: tool.bg, border: `1px solid ${tool.border}` }">
            <component :is="tool.svgIcon" class="tool-svg" :style="{ color: tool.color }" />
          </div>
          <div class="tool-meta">
            <div class="tool-name">{{ tool.name }}</div>
            <div class="tool-type">{{ tool.type }}</div>
          </div>
          <el-switch
            v-model="tool.enabled"
            :active-color="tool.color"
            inactive-color="var(--text-quaternary)"
            @change="(v: string | number | boolean) => onToggle(tool, v as boolean)"
          />
        </div>

        <!-- 描述 -->
        <div class="tool-desc">{{ tool.description }}</div>

        <!-- 能力标签 -->
        <div class="tool-caps">
          <span v-for="cap in tool.caps" :key="cap" class="cap-tag">{{ cap }}</span>
        </div>

        <!-- 性能指标 — 玻璃网格 -->
        <div class="tool-metrics">
          <div class="metric-item">
            <div class="metric-val">{{ formatNum(tool.calls) }}</div>
            <div class="metric-key">调用次数</div>
          </div>
          <div class="metric-sep"></div>
          <div class="metric-item">
            <div class="metric-val" :class="getLatencyClass(tool.avgLatency)">{{ tool.avgLatency }}ms</div>
            <div class="metric-key">平均延迟</div>
          </div>
          <div class="metric-sep"></div>
          <div class="metric-item">
            <div class="metric-val" style="color: var(--brand-green)">--</div>
            <div class="metric-key">成功率</div>
          </div>
        </div>

        <!-- 测试按钮 -->
        <div class="tool-footer">
          <el-button size="small" :disabled="!tool.enabled" :loading="tool.testing" @click="testTool(tool)">
            <el-icon><VideoPlay /></el-icon>
            测试工具
          </el-button>
          <span class="tool-status-text" :class="tool.enabled ? 'enabled' : 'disabled'">
            {{ tool.enabled ? '[ 运行中 ]' : '[ 已停用 ]' }}
          </span>
        </div>
      </div>
    </div>

    <!-- 调用日志 — 玻璃卡片 -->
    <el-card class="log-card">
      <template #header>
        <div class="card-head">
          <span style="font-weight: 600; color: var(--text-primary)">最近调用日志</span>
          <el-button size="small" text @click="clearLogs">清空</el-button>
        </div>
      </template>
      <div v-if="callLogs.length" class="log-list">
        <div v-for="(log, i) in callLogs" :key="i" class="log-item">
          <span class="log-time">{{ log.time }}</span>
          <span class="log-tool" :style="{ color: getToolColor(log.tool) }">{{ log.tool }}</span>
          <span class="log-latency">{{ log.latency }}ms</span>
          <span class="log-status" :class="log.success ? 'ok' : 'err'">
            {{ log.success ? '[ OK ]' : '[ FAIL ]' }}
          </span>
        </div>
      </div>
      <div v-else class="log-empty">暂无调用记录</div>
    </el-card>

    <!-- 测试弹窗 — 玻璃材质 -->
    <el-dialog v-model="testDialogVisible" :title="`测试：${currentTool?.name}`" width="520px" class="liquid-dialog">
      <div v-if="testResult" class="test-result">
        <div class="test-result-header">
          <el-tag :type="testResult.success ? 'success' : 'danger'" size="small">
            {{ testResult.success ? '调用成功' : '调用失败' }}
          </el-tag>
          <span style="font-size: 12px; color: var(--text-secondary)">耗时 {{ testResult.latency }}ms</span>
        </div>
        <pre class="test-result-body">{{ testResult.output }}</pre>
      </div>
      <template #footer>
        <el-button @click="testDialogVisible = false">关闭</el-button>
        <el-button type="primary" :loading="testRunning" @click="runTest"> 运行测试 </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, h } from 'vue'
import { ElMessage } from 'element-plus'
import { Refresh, VideoPlay } from '@element-plus/icons-vue'
import { mcpApi } from '@/api/mcp'

interface Tool {
  dbId: number
  toolName: string
  name: string
  type: string
  description: string
  caps: string[]
  color: string
  bg: string
  border: string
  svgIcon: any
  enabled: boolean
  testing: boolean
  calls: number
  avgLatency: number
}

const loading = ref(false)
const testDialogVisible = ref(false)
const currentTool = ref<Tool | null>(null)
const testResult = ref<any>(null)
const testRunning = ref(false)

const DocSearchSvg = {
  render: () =>
    h('svg', { viewBox: '0 0 24 24', fill: 'currentColor', width: '20', height: '20' }, [
      h('path', {
        d: 'M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8l-6-6zm4 18H6V4h7v5h5v11zM8 15h8v2H8v-2zm0-4h8v2H8v-2z',
      }),
    ]),
}
const KeywordSvg = {
  render: () =>
    h('svg', { viewBox: '0 0 24 24', fill: 'currentColor', width: '20', height: '20' }, [
      h('path', {
        d: 'M9.5 3A6.5 6.5 0 0 1 16 9.5c0 1.61-.59 3.09-1.56 4.23l.27.27H16l4.5 4.5-1.5 1.5L15 15.5v-1.29l-.27-.27A6.5 6.5 0 1 1 9.5 3zm0 2C7 5 5 7 5 9.5S7 14 9.5 14 14 12 14 9.5 12 5 9.5 5z',
      }),
    ]),
}
const WebSearchSvg = {
  render: () =>
    h(
      'svg',
      {
        viewBox: '0 0 24 24',
        fill: 'none',
        width: '20',
        height: '20',
        stroke: 'currentColor',
        'stroke-width': '1.5',
        'stroke-linecap': 'round',
        'stroke-linejoin': 'round',
      },
      [
        // 中心圆点 — 代表网络节点
        h('circle', { cx: '12', cy: '12', r: '3', fill: 'currentColor', 'fill-opacity': '0.2' }),
        h('circle', { cx: '12', cy: '12', r: '1.5', fill: 'currentColor' }),
        // 外环 — 全球网络
        h('circle', { cx: '12', cy: '12', r: '8', 'stroke-opacity': '0.4' }),
        // 经线
        h('path', { d: 'M12 4a8 8 0 0 1 0 16', 'stroke-opacity': '0.3' }),
        h('path', { d: 'M12 4a8 8 0 0 0 0 16', 'stroke-opacity': '0.3' }),
        // 纬线
        h('path', { d: 'M4 12h16', 'stroke-opacity': '0.3' }),
        h('path', { d: 'M5.5 8h13', 'stroke-opacity': '0.2' }),
        h('path', { d: 'M5.5 16h13', 'stroke-opacity': '0.2' }),
        // 搜索射线/连接 — 从中心向外扩散
        h('line', { x1: '15.5', y1: '15.5', x2: '19', y2: '19', 'stroke-opacity': '0.8' }),
        h('circle', { cx: '19', cy: '19', r: '1.5', fill: 'currentColor', 'fill-opacity': '0.9' }),
        // 外围信号点
        h('circle', { cx: '20', cy: '7', r: '1', fill: 'currentColor', 'fill-opacity': '0.5' }),
        h('circle', { cx: '6', cy: '5', r: '0.8', fill: 'currentColor', 'fill-opacity': '0.4' }),
        h('circle', { cx: '4', cy: '18', r: '1', fill: 'currentColor', 'fill-opacity': '0.5' }),
        // 连接线
        h('line', { x1: '14.5', y1: '10', x2: '19.5', y2: '7.5', 'stroke-opacity': '0.3' }),
        h('line', { x1: '9.5', y1: '10', x2: '6.2', y2: '5.8', 'stroke-opacity': '0.3' }),
        h('line', { x1: '9.5', y1: '14', x2: '4.8', y2: '17.2', 'stroke-opacity': '0.3' }),
      ]
    ),
}
const MemorySvg = {
  render: () =>
    h('svg', { viewBox: '0 0 24 24', fill: 'currentColor', width: '20', height: '20' }, [
      h('path', {
        d: 'M12 3C7.03 3 3 7.03 3 12s4.03 9 9 9 9-4.03 9-9-4.03-9-9-9zm0 16c-3.86 0-7-3.14-7-7s3.14-7 7-7 7 3.14 7 7-3.14 7-7 7zm.5-11h-1v5.25l4.5 2.67.75-1.23-3.75-2.22V8z',
      }),
    ]),
}

const TOOL_DISPLAY: Record<
  string,
  {
    name: string
    type: string
    description: string
    caps: string[]
    color: string
    bg: string
    border: string
    svgIcon: any
  }
> = {
  doc_search: {
    name: 'DocSearch',
    type: 'RAG 检索工具',
    description:
      '在知识库中进行语义向量检索，结合 BM25 关键词匹配，通过 RRF 融合与 Cross-Encoder 重排序返回最相关文档片段',
    caps: ['向量检索', 'BM25', 'RRF融合', '重排序'],
    color: 'var(--brand-blue)',
    bg: 'rgba(10,132,255,0.1)',
    border: 'rgba(10,132,255,0.2)',
    svgIcon: DocSearchSvg,
  },
  keyword_search: {
    name: 'KeywordSearch',
    type: '关键词搜索工具',
    description: '基于 BM25 算法进行纯关键词全文检索，适合精确匹配特定术语或专有名词的查询场景',
    caps: ['全文索引', 'BM25', '精确匹配'],
    color: 'var(--brand-indigo)',
    bg: 'rgba(94,92,230,0.1)',
    border: 'rgba(94,92,230,0.2)',
    svgIcon: KeywordSvg,
  },
  web_search: {
    name: 'WebSearch',
    type: '互联网搜索工具',
    description: '调用阿里云 OpenSearch 获取实时网络信息，补充知识库中未涵盖的最新内容',
    caps: ['实时数据', '网络搜索', 'OpenSearch'],
    color: 'var(--brand-green)',
    bg: 'rgba(48,209,88,0.1)',
    border: 'rgba(48,209,88,0.2)',
    svgIcon: WebSearchSvg,
  },
  recall_memory: {
    name: 'RecallMemory',
    type: '记忆召回工具',
    description: '从 Redis 读取用户跨会话长期记忆，用于追问和个性化回答场景',
    caps: ['长期记忆', 'Redis', '个性化'],
    color: 'var(--warning)',
    bg: 'rgba(255,159,10,0.1)',
    border: 'rgba(255,159,10,0.2)',
    svgIcon: MemorySvg,
  },
  store_memory: {
    name: 'StoreMemory',
    type: '记忆写入工具',
    description: '将用户明确表达的偏好、称呼等长期事实持久化到 Redis，TTL 30 天',
    caps: ['长期记忆', 'Redis', '写入'],
    color: 'var(--brand-orange)',
    bg: 'rgba(255,159,10,0.1)',
    border: 'rgba(255,159,10,0.2)',
    svgIcon: MemorySvg,
  },
}

const tools = ref<Tool[]>([])
const callLogs = ref<{ time: string; tool: string; latency: number; success: boolean; testResult: string }[]>([])

const enabledCount = computed(() => tools.value.filter((t) => t.enabled).length)

const loadStats = async () => {
  loading.value = true
  try {
    const list = await mcpApi.listTools()
    tools.value = list.map((t) => {
      const display = TOOL_DISPLAY[t.name] ?? {
        name: t.name,
        type: t.mode === 'remote' ? '远程工具' : '内置工具',
        description: t.description ?? '',
        caps: [],
        color: 'var(--text-tertiary)',
        bg: 'rgba(255,255,255,0.06)',
        border: 'rgba(255,255,255,0.12)',
        svgIcon: DocSearchSvg,
      }
      return {
        dbId: t.id,
        toolName: t.name,
        ...display,
        enabled: t.status === 'active',
        testing: false,
        calls: t.callCount ?? 0,
        avgLatency: t.avgLatencyMs ?? 0,
      }
    })
  } catch {
    ElMessage.error('加载工具列表失败')
  } finally {
    loading.value = false
  }
}

onMounted(loadStats)

const onToggle = async (tool: Tool, val: boolean) => {
  const newStatus = val ? 'active' : 'disabled'
  try {
    await mcpApi.updateStatus(tool.dbId, newStatus)
    tool.enabled = val
    ElMessage.success(`${tool.name} 已${val ? '启用' : '停用'}`)
  } catch {
    tool.enabled = !val
    ElMessage.error('状态更新失败')
  }
}

const testTool = (tool: Tool) => {
  currentTool.value = tool
  testResult.value = null
  testDialogVisible.value = true
}

const runTest = async () => {
  if (!currentTool.value) return
  testRunning.value = true
  testResult.value = null
  try {
    const res = await mcpApi.testTool(currentTool.value.dbId)
    const success = res.testResult === 'SUCCESS'
    testResult.value = {
      success,
      latency: res.latencyMs,
      output: JSON.stringify(res.sampleOutput ?? { message: res.message }, null, 2),
    }
    callLogs.value.unshift({
      time: new Date().toLocaleTimeString('zh-CN', { hour12: false }),
      tool: currentTool.value.name,
      latency: res.latencyMs,
      success,
      testResult: res.testResult,
    })
    if (callLogs.value.length > 20) callLogs.value.pop()
    await loadStats()
  } catch (e: any) {
    testResult.value = { success: false, latency: 0, output: e?.message ?? '请求失败' }
  } finally {
    testRunning.value = false
  }
}

const clearLogs = () => {
  callLogs.value = []
}

const getLatencyClass = (ms: number) => {
  if (ms < 100) return 'lat-fast'
  if (ms < 500) return 'lat-ok'
  return 'lat-slow'
}
const getToolColor = (name: string) => {
  const map: Record<string, string> = {
    DocSearch: 'var(--brand-blue)',
    KeywordSearch: 'var(--brand-indigo)',
    WebSearch: 'var(--brand-green)',
    RecallMemory: 'var(--warning)',
    StoreMemory: 'var(--brand-orange)',
  }
  return map[name] || 'var(--text-tertiary)'
}
const formatNum = (n: number) => (n >= 1000 ? `${(n / 1000).toFixed(1)}k` : String(n))
</script>

<style scoped>
.mcp-page {
  display: flex;
  flex-direction: column;
  gap: 20px;
  overflow-y: auto;
}

.mcp-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.page-h2 {
  font-size: 22px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 4px;
}
.page-desc {
  font-size: 13px;
  color: var(--text-secondary);
}
.header-actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.online-dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--brand-green);
  margin-right: 6px;
  animation: pulse 2s infinite;
}
@keyframes pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.4;
  }
}

/* 工具网格 — 玻璃卡片，悬停发光 */
.tools-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px;
}

.tool-card {
  background: var(--glass-bg);
  backdrop-filter: blur(30px) saturate(160%);
  -webkit-backdrop-filter: blur(30px) saturate(160%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
  transition: all 0.4s var(--ease-spring);
  position: relative;
  overflow: hidden;
  animation: liquid-fade-in-up 0.6s var(--ease-spring) forwards;
  opacity: 0;
}
.tool-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 40%;
  border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.1) 0%, transparent 100%);
  pointer-events: none;
  z-index: 1;
}
.tool-card.enabled {
  border-color: rgba(255, 255, 255, 0.09);
}
.tool-card.enabled:hover {
  border-color: var(--glass-border-bright);
  box-shadow: var(--shadow-glow-blue);
  transform: translateY(-4px) scale(1.01);
  background: var(--glass-bg-hover);
}
.tool-card.disabled {
  opacity: 0.55;
}

.tool-header {
  display: flex;
  align-items: center;
  gap: 12px;
  position: relative;
  z-index: 2;
}
.tool-icon {
  width: 44px;
  height: 44px;
  border-radius: var(--radius-md);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}
.tool-svg {
  display: block;
}
.tool-meta {
  flex: 1;
}
.tool-name {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}
.tool-type {
  font-size: 11px;
  color: var(--text-secondary);
  margin-top: 2px;
}

.tool-desc {
  font-size: 12.5px;
  color: var(--text-secondary);
  line-height: 1.6;
  position: relative;
  z-index: 2;
}

.tool-caps {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  position: relative;
  z-index: 2;
}
.cap-tag {
  font-size: 11px;
  font-weight: 600;
  background: var(--glass-bg);
  backdrop-filter: blur(16px) saturate(140%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-pill);
  padding: 2px 8px;
  color: var(--text-tertiary);
  transition: all 0.3s var(--ease-spring);
}
.cap-tag:hover {
  background: var(--glass-bg-hover);
  border-color: var(--glass-border-bright);
  color: var(--text-secondary);
}

/* 性能指标 — 玻璃网格 */
.tool-metrics {
  display: flex;
  align-items: center;
  background: var(--glass-bg);
  backdrop-filter: blur(20px) saturate(150%);
  border-radius: var(--radius-md);
  padding: 10px 14px;
  border: 1px solid var(--glass-border);
  position: relative;
  z-index: 2;
  transition: all 0.3s var(--ease-spring);
}
.tool-card:hover .tool-metrics {
  border-color: var(--glass-border-bright);
  background: var(--glass-bg-hover);
}
.metric-item {
  flex: 1;
  text-align: center;
}
.metric-sep {
  width: 1px;
  height: 28px;
  background: var(--glass-border);
}
.metric-val {
  font-size: 18px;
  font-weight: 800;
  font-family: var(--font-mono);
  color: var(--text-primary);
}
.metric-key {
  font-size: 10px;
  color: var(--text-tertiary);
  margin-top: 2px;
  text-transform: uppercase;
  letter-spacing: 0.5px;
}
.lat-fast {
  color: var(--brand-green);
}
.lat-ok {
  color: var(--warning);
}
.lat-slow {
  color: var(--danger);
}

.tool-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-top: 4px;
  position: relative;
  z-index: 2;
}
.tool-status-text {
  font-size: 11px;
  font-weight: 600;
}
.tool-status-text.enabled {
  color: var(--brand-green);
}
.tool-status-text.disabled {
  color: var(--text-tertiary);
}

/* 日志卡 — 玻璃卡片 */
.log-card :deep(.el-card) {
  background: var(--glass-bg) !important;
  backdrop-filter: blur(30px) saturate(160%) !important;
  -webkit-backdrop-filter: blur(30px) saturate(160%) !important;
  border: 1px solid var(--glass-border) !important;
  border-radius: var(--radius-lg) !important;
  box-shadow: var(--shadow-sm) !important;
}
.log-card :deep(.el-card__header) {
  padding: 12px 16px !important;
  border-bottom: 1px solid var(--glass-border) !important;
}
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.log-list {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.log-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 8px 12px;
  border-radius: var(--radius-md);
  font-size: 12px;
  transition: all 0.15s var(--ease-spring);
  background: var(--glass-bg);
  backdrop-filter: blur(20px) saturate(150%);
  border: 1px solid transparent;
  margin-bottom: 2px;
}
.log-item:hover {
  background: var(--glass-bg-hover);
  border-color: var(--glass-border);
  transform: translateX(4px);
}
.log-time {
  color: var(--text-tertiary);
  font-family: var(--font-mono);
  flex-shrink: 0;
  min-width: 70px;
}
.log-tool {
  font-weight: 700;
  min-width: 110px;
  flex-shrink: 0;
}
.log-latency {
  color: var(--text-secondary);
  font-family: var(--font-mono);
  min-width: 60px;
  text-align: right;
  flex-shrink: 0;
}
.log-status {
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
}
.log-status.ok {
  color: var(--brand-green);
}
.log-status.err {
  color: var(--danger);
}
.log-empty {
  text-align: center;
  color: var(--text-tertiary);
  padding: 24px;
  font-size: 13px;
}

/* 测试结果 — 玻璃材质 */
.test-result {
  margin-top: 16px;
  background: var(--glass-bg);
  backdrop-filter: blur(20px) saturate(150%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  overflow: hidden;
}
.test-result-header {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 14px;
  border-bottom: 1px solid var(--glass-border);
}
.test-result-body {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-secondary);
  padding: 14px;
  overflow-x: auto;
  margin: 0;
  line-height: 1.55;
}

/* Element Plus 弹窗覆盖 */
.liquid-dialog :deep(.el-dialog) {
  background: var(--bg-elevated) !important;
  backdrop-filter: blur(60px) saturate(200%) !important;
  -webkit-backdrop-filter: blur(60px) saturate(200%) !important;
  border: 1px solid var(--glass-border) !important;
  border-radius: var(--radius-xl) !important;
  box-shadow: var(--shadow-lg) !important;
}
.liquid-dialog :deep(.el-dialog__header) {
  padding: 16px 20px !important;
  border-bottom: 1px solid var(--glass-border) !important;
}
.liquid-dialog :deep(.el-dialog__title) {
  color: var(--text-primary) !important;
  font-weight: 600 !important;
}
.liquid-dialog :deep(.el-dialog__body) {
  padding: 20px !important;
  color: var(--text-secondary) !important;
}
.liquid-dialog :deep(.el-dialog__footer) {
  padding: 12px 20px 16px !important;
  border-top: 1px solid var(--glass-border) !important;
}

@keyframes liquid-fade-in-up {
  from {
    opacity: 0;
    transform: translateY(24px) scale(0.96);
    filter: blur(8px);
  }
  to {
    opacity: 1;
    transform: translateY(0) scale(1);
    filter: blur(0);
  }
}
</style>
