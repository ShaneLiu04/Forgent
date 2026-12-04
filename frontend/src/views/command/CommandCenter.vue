<template>
  <div class="craft">
    <!-- ===== 任务历史 ===== -->
    <aside class="history">
      <button class="new-task" @click="reset">
        <el-icon size="15"><Plus /></el-icon>
        <span>新建任务</span>
      </button>
      <div class="eyebrow history-title">最近任务</div>
      <div class="history-list">
        <div v-for="h in history" :key="h.craftId" class="history-item" :title="h.goal">
          <span class="status-dot" :class="historyTone(h.status)" />
          <div class="history-text">
            <span class="history-goal">{{ h.goal }}</span>
            <span class="history-meta mono">
              {{ h.craftId }} · {{ statusText[h.status] || h.status }}
              <template v-if="h.qualityScore"> · Q {{ h.qualityScore.toFixed(2) }}</template>
            </span>
          </div>
        </div>
        <div v-if="!history.length" class="history-empty">还没有任务</div>
      </div>
    </aside>

    <!-- ===== 主区 ===== -->
    <section class="stage">
      <div ref="scrollRef" class="scroller">
        <!-- 空状态 -->
        <div v-if="phase === 'idle'" class="intro">
          <span class="intro-badge"
            ><el-icon size="13"><Cpu /></el-icon> Craft 任务引擎</span
          >
          <h1 class="intro-title">描述目标，Forgent 负责规划、执行与自检。</h1>
          <p class="intro-sub">
            自动拆解为带依赖的步骤，调度检索与 MCP 工具执行，Reviewer 四维评分不达标即重规划；关键节点可暂停等待你确认。
          </p>
          <div class="examples">
            <button v-for="e in examples" :key="e.goal" class="example" @click="start(e.goal)">
              <span class="example-kind">{{ e.kind }}</span>
              <span class="example-goal">{{ e.goal }}</span>
              <el-icon size="14" class="example-go"><Right /></el-icon>
            </button>
          </div>
        </div>

        <!-- 执行视图 -->
        <div v-else class="run">
          <!-- 目标卡 -->
          <header class="goal-card">
            <div class="goal-top">
              <span class="phase-chip" :class="phase">
                <span v-if="phase === 'planning' || phase === 'running'" class="chip-spinner" />
                {{ phaseText }}
              </span>
              <span v-if="mode" class="meta-chip mono">{{ mode }}</span>
              <span v-if="craftId" class="meta-chip mono">{{ craftId }}</span>
              <span class="goal-time mono">{{ elapsedLabel }}</span>
            </div>
            <h2 class="goal-text">{{ goal }}</h2>
            <div v-if="steps.length" class="goal-stats">
              <div>
                <b class="mono">{{ steps.length }}</b
                ><span>步骤</span>
              </div>
              <div>
                <b class="mono">{{ levels.length }}</b
                ><span>执行层级</span>
              </div>
              <div>
                <b class="mono">{{ toolCount }}</b
                ><span>工具</span>
              </div>
              <div v-if="budget?.tokens">
                <b class="mono">{{ (budget.tokens / 1000).toFixed(0) }}k</b><span>Token 预算</span>
              </div>
            </div>
            <div v-if="phase === 'running' || phase === 'planning'" class="progress-line"><i /></div>
          </header>

          <!-- 拦截 / 失败 -->
          <div v-if="phase === 'blocked' || phase === 'error'" class="alert-card">
            <el-icon size="16"><WarningFilled /></el-icon>
            <div>
              <b>{{ phase === 'blocked' ? '目标被安全策略拦截' : '任务执行失败' }}</b>
              <p>{{ errorText }}</p>
            </div>
          </div>

          <!-- 人工确认 -->
          <transition name="fade">
            <div v-if="phase === 'waiting'" class="confirm-card">
              <div class="confirm-head">
                <el-icon size="16"><Opportunity /></el-icon>
                <b>需要你的确认</b>
                <span class="mono confirm-id">{{ craftId }}</span>
              </div>
              <p class="confirm-q">{{ question }}</p>
              <el-input
                v-if="revising"
                v-model="feedback"
                type="textarea"
                :autosize="{ minRows: 2, maxRows: 5 }"
                placeholder="说明需要怎么调整，例如：先对比开源方案，再给出成本估算"
              />
              <div class="confirm-actions">
                <template v-if="!revising">
                  <button class="btn solid" :disabled="resuming" @click="resume('确认')">批准并执行</button>
                  <button class="btn ghost" @click="revising = true">提出修改</button>
                </template>
                <template v-else>
                  <button class="btn solid" :disabled="!feedback.trim() || resuming" @click="resume(feedback.trim())">
                    按意见重新规划
                  </button>
                  <button class="btn ghost" @click="revising = false">返回</button>
                </template>
              </div>
            </div>
          </transition>

          <!-- 计划 -->
          <section v-if="steps.length" class="block">
            <div class="block-head">
              <h3>执行计划</h3>
              <span class="block-meta">{{ completedCount }}/{{ steps.length }} 完成</span>
            </div>
            <ol class="levels">
              <li v-for="(level, li) in levels" :key="li" class="level">
                <span class="level-no mono">{{ li + 1 }}</span>
                <div class="level-steps" :class="{ parallel: level.length > 1 }">
                  <article v-for="s in level" :key="s.id" class="step" :class="s.status.toLowerCase()">
                    <div class="step-top">
                      <span class="step-icon">
                        <el-icon v-if="s.status === 'COMPLETED'" size="13"><Check /></el-icon>
                        <el-icon v-else-if="s.status === 'FAILED'" size="13"><Close /></el-icon>
                        <span v-else class="step-ring" />
                      </span>
                      <span class="step-name">{{ s.name }}</span>
                      <span v-if="s.checkpoint" class="tag warn">检查点</span>
                      <span v-if="s.priority === 'HIGH'" class="tag">高优先</span>
                    </div>
                    <p class="step-desc">{{ s.description }}</p>
                    <div v-if="s.tools?.length || s.dependencies?.length" class="step-meta">
                      <span v-for="t in s.tools" :key="t" class="tool mono">{{ t }}</span>
                      <span v-if="s.dependencies?.length" class="deps mono">
                        ← {{ s.dependencies.map(stepName).join('、') }}
                      </span>
                    </div>
                  </article>
                </div>
              </li>
            </ol>
          </section>

          <!-- 推理轨迹 -->
          <section v-if="trace.length" class="block">
            <div class="block-head">
              <h3>推理轨迹</h3>
              <span class="block-meta">观察 · 思考 · 行动 · 检查</span>
            </div>
            <ol class="trace">
              <li v-for="(t, i) in trace" :key="i" :style="{ animationDelay: `${i * 70}ms` }">
                <span class="trace-tag mono" :class="t.kind">{{ t.label }}</span>
                <span class="trace-text">{{ t.text }}</span>
              </li>
            </ol>
          </section>

          <!-- 输出 -->
          <section v-if="output" class="block output">
            <div class="block-head">
              <h3>交付结果</h3>
              <div class="output-actions">
                <button class="act" title="复制 Markdown" @click="copyOutput">
                  <el-icon size="14"><CopyDocument /></el-icon>
                </button>
                <button class="act" title="存为笔记" @click="saveOutputAs('note')">
                  <el-icon size="14"><Notebook /></el-icon>
                </button>
                <button class="act" title="存到输出中心" @click="saveOutputAs('output')">
                  <el-icon size="14"><Files /></el-icon>
                </button>
                <el-rate v-model="rating" size="small" @change="rate" />
              </div>
            </div>
            <div class="md-body output-body" v-html="outputHtml" />
          </section>
        </div>
      </div>

      <!-- ===== 输入 ===== -->
      <div class="composer-wrap">
        <div class="composer">
          <textarea
            v-model="draft"
            rows="1"
            :disabled="busy"
            :placeholder="busy ? '任务执行中…' : '描述一个需要多步骤完成的目标，Enter 开始'"
            @keydown.enter.exact.prevent="start(draft)"
          />
          <div class="composer-bar">
            <el-select
              v-model="selectedKbIds"
              multiple
              collapse-tags
              collapse-tags-tooltip
              placeholder="全部知识库"
              size="small"
              class="kb-select"
            >
              <el-option v-for="kb in knowledgeBases" :key="kb.id" :label="kb.name" :value="kb.id" />
            </el-select>
            <span class="composer-hint">规划 → 执行 → 自检 → 交付</span>
            <button class="send" :disabled="!draft.trim() || busy" title="开始" @click="start(draft)">
              <el-icon size="16"><ArrowUp /></el-icon>
            </button>
          </div>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { notifySaved } from '@/utils/notify'
import { ref, computed, onMounted, onUnmounted, nextTick } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import {
  ArrowUp,
  Check,
  Close,
  CopyDocument,
  Cpu,
  Files,
  Notebook,
  Opportunity,
  Plus,
  Right,
  WarningFilled,
} from '@element-plus/icons-vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import { craftApi, type CraftTask } from '@/api/craft'
import { knowledgeApi } from '@/api/knowledge'
import { noteApi, outputApi } from '@/api/studio'
import { toNoteTitle } from '@/utils/markdown'

type Phase = 'idle' | 'planning' | 'waiting' | 'running' | 'done' | 'error' | 'blocked'

interface PlanStep {
  id: string
  name: string
  description: string
  order: number
  status: 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'SKIPPED'
  priority?: string
  tools?: string[]
  dependencies?: string[]
  checkpoint?: boolean
}

const route = useRoute()

const phase = ref<Phase>('idle')
const goal = ref('')
const draft = ref('')
const craftId = ref('')
const mode = ref('')
const budget = ref<{ tokens?: number; timeMs?: number } | null>(null)
const steps = ref<PlanStep[]>([])
const trace = ref<{ kind: string; label: string; text: string }[]>([])
const output = ref('')
const question = ref('')
const errorText = ref('')
const revising = ref(false)
const feedback = ref('')
const resuming = ref(false)
const rating = ref(0)
const startedAt = ref(0)
const elapsedMs = ref(0)
const history = ref<CraftTask[]>([])
const knowledgeBases = ref<{ id: number; name: string }[]>([])
const selectedKbIds = ref<number[]>([])
const scrollRef = ref<HTMLElement>()

let source: EventSource | null = null
let ticker: number | null = null

const examples = [
  { kind: '调研', goal: '调研企业知识库 RAG 方案并给出选型建议' },
  { kind: '对比', goal: '对比三家向量数据库的运维成本，输出决策表' },
  { kind: '协作', goal: '为客服 FAQ 生成培训测验，先给我确认计划' },
]

const statusText: Record<string, string> = {
  COMPLETED: '已完成',
  RUNNING: '执行中',
  PAUSED: '待确认',
  FAILED: '失败',
  PLANNED: '已规划',
}

const phaseText = computed(
  () =>
    ({
      idle: '',
      planning: '正在规划',
      waiting: '等待确认',
      running: '执行中',
      done: '已完成',
      error: '失败',
      blocked: '已拦截',
    })[phase.value]
)

const busy = computed(() => ['planning', 'running', 'waiting'].includes(phase.value))

const levels = computed(() => {
  const byOrder = new Map<number, PlanStep[]>()
  for (const s of steps.value) {
    const list = byOrder.get(s.order) || []
    list.push(s)
    byOrder.set(s.order, list)
  }
  return [...byOrder.entries()].sort((a, b) => a[0] - b[0]).map(([, v]) => v)
})

const toolCount = computed(() => new Set(steps.value.flatMap((s) => s.tools || [])).size)
const completedCount = computed(() => steps.value.filter((s) => s.status === 'COMPLETED').length)
const outputHtml = computed(() => (output.value ? DOMPurify.sanitize(marked.parse(output.value) as string) : ''))

const elapsedLabel = computed(() => {
  const s = Math.floor(elapsedMs.value / 1000)
  return `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`
})

const stepName = (id: string) => steps.value.find((s) => s.id === id)?.name || id

const historyTone = (s: string) =>
  s === 'COMPLETED' ? 'online' : s === 'FAILED' ? 'offline' : s === 'PAUSED' ? 'warning' : 'processing'

const TRACE_KINDS: Record<string, [string, string]> = {
  O: ['observe', '观察'],
  T: ['think', '思考'],
  A: ['act', '行动'],
  C: ['check', '检查'],
  HUMAN: ['human', '人工'],
}

const parseTrace = (lines: string[]) =>
  lines.map((line) => {
    const m = line.match(/^\[(\w+)\]\s*(.*)$/)
    const [kind, label] = (m && TRACE_KINDS[m[1]!]) || ['think', '记录']
    return { kind, label, text: m ? m[2]! : line }
  })

// ── 生命周期 ──
onMounted(async () => {
  await Promise.all([loadHistory(), loadKnowledgeBases()])
  const cid = route.params['craftId'] as string | undefined
  if (cid) {
    try {
      const st = await craftApi.getStatus(cid)
      craftId.value = st.craftId
      goal.value = st.goal || cid
      phase.value = st.status === 'COMPLETED' ? 'done' : st.status === 'FAILED' ? 'error' : 'running'
    } catch {
      /* 任务不存在时保持空状态 */
    }
  }
})

onUnmounted(() => {
  source?.close()
  stopTicker()
})

async function loadHistory() {
  try {
    history.value = (await craftApi.getHistory()) || []
  } catch {
    history.value = []
  }
}

async function loadKnowledgeBases() {
  try {
    const res = await knowledgeApi.list({ size: 50, status: 'ready' })
    knowledgeBases.value = (res.records || []).map((kb: any) => ({ id: kb.id, name: kb.name }))
  } catch {
    /* 知识库不可用时退化为全库 */
  }
}

// ── 执行 ──
function startTicker() {
  stopTicker()
  startedAt.value = Date.now()
  elapsedMs.value = 0
  ticker = window.setInterval(() => (elapsedMs.value = Date.now() - startedAt.value), 250)
}

function stopTicker() {
  if (ticker !== null) {
    clearInterval(ticker)
    ticker = null
  }
}

function reset() {
  source?.close()
  source = null
  stopTicker()
  phase.value = 'idle'
  goal.value = ''
  craftId.value = ''
  mode.value = ''
  budget.value = null
  steps.value = []
  trace.value = []
  output.value = ''
  question.value = ''
  errorText.value = ''
  revising.value = false
  feedback.value = ''
  rating.value = 0
  elapsedMs.value = 0
}

async function start(text: string) {
  const g = text.trim()
  if (!g || busy.value) return
  reset()
  goal.value = g
  draft.value = ''
  phase.value = 'planning'
  startTicker()

  try {
    source = await craftApi.streamCraft(g, selectedKbIds.value)
  } catch {
    fail('无法建立任务流连接，请重新登录后重试')
    return
  }

  const on = (name: string, fn: (d: any) => void) =>
    source!.addEventListener(name, (e) => {
      fn(JSON.parse((e as MessageEvent).data))
      scrollToBottom()
    })

  on('blocked', (d) => {
    phase.value = 'blocked'
    errorText.value = d.reason
    finish()
  })

  on('plan', (d) => {
    craftId.value = d.craftId
    mode.value = d.mode
    budget.value = d.estimatedBudget || null
    steps.value = d.steps || []
    phase.value = 'running'
    revising.value = false
  })

  const waitForHuman = (d: any) => {
    craftId.value = d.craftId
    question.value = d.question
    steps.value = d.plan || steps.value
    phase.value = 'waiting'
    stopTicker()
  }
  on('checkpoint', waitForHuman)
  on('human_input_required', waitForHuman)

  on('done', (d) => {
    craftId.value = d.craftId || craftId.value
    output.value = d.output || ''
    trace.value = parseTrace(d.trace || [])
    if (d.elapsedMs) elapsedMs.value = d.elapsedMs
    steps.value = steps.value.map((s) =>
      s.status === 'FAILED' || s.status === 'SKIPPED' ? s : { ...s, status: 'COMPLETED' }
    )
    phase.value = 'done'
    finish()
    loadHistory()
  })

  on('error', (d) => {
    if (d?.error) fail(d.error)
  })

  source.onerror = () => {
    if (phase.value !== 'done' && phase.value !== 'waiting') fail('任务流连接中断')
  }
}

function fail(reason: string) {
  phase.value = 'error'
  errorText.value = reason
  finish()
}

function finish() {
  stopTicker()
  source?.close()
  source = null
}

async function resume(response: string) {
  if (!craftId.value) return
  resuming.value = true
  try {
    await craftApi.resumeCraft(craftId.value, response)
    phase.value = 'running'
    revising.value = false
    feedback.value = ''
    const already = elapsedMs.value
    startTicker()
    startedAt.value -= already
  } catch {
    ElMessage.error('提交失败，请重试')
  } finally {
    resuming.value = false
  }
}

async function copyOutput() {
  await navigator.clipboard.writeText(output.value)
  ElMessage.success('已复制')
}

async function saveOutputAs(target: 'note' | 'output') {
  const title = toNoteTitle(goal.value, '任务交付')
  if (target === 'note') {
    const note = await noteApi.create({ title, content: output.value, tags: JSON.stringify(['任务']) })
    notifySaved('已存为笔记', `/notes/${note.id}`)
  } else {
    await outputApi.create({ title, outputType: 'report', sourceType: 'craft', content: output.value })
    notifySaved('已保存到输出中心', '/output-center')
  }
}

async function rate(v: number) {
  if (!craftId.value) return
  try {
    await craftApi.submitFeedback(craftId.value, v)
    ElMessage.success('感谢反馈')
  } catch {
    /* 错误提示由拦截器处理 */
  }
}

function scrollToBottom() {
  nextTick(() => {
    const el = scrollRef.value
    if (el) el.scrollTo({ top: el.scrollHeight, behavior: 'smooth' })
  })
}
</script>

<style scoped>
.craft {
  display: flex;
  height: 100%;
  min-height: 0;
}

/* ── 历史 ── */
.history {
  width: 260px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  padding: 14px 10px;
  border-right: 1px solid var(--hairline);
}

.new-task {
  height: 36px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 12px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-sm);
  background: var(--bg-raised);
  color: var(--text-primary);
  font: inherit;
  font-size: 13.5px;
  font-weight: 550;
  cursor: pointer;
}

.new-task:hover {
  background: var(--bg-hover);
}

.history-title {
  padding: 18px 8px 8px;
}

.history-list {
  flex: 1;
  overflow-y: auto;
}

.history-item {
  display: flex;
  gap: 10px;
  padding: 9px 10px;
  border-radius: var(--radius-sm);
  cursor: default;
}

.history-item:hover {
  background: var(--bg-hover);
}

.history-item .status-dot {
  margin-top: 6px;
  flex-shrink: 0;
}

.history-text {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.history-goal {
  font-size: 13px;
  color: var(--text-primary);
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.history-meta {
  font-size: 11px;
  color: var(--text-tertiary);
}

.history-empty {
  padding: 20px 8px;
  font-size: 13px;
  color: var(--text-tertiary);
}

/* ── 主区 ── */
.stage {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.scroller {
  flex: 1;
  overflow-y: auto;
  padding: 0 28px;
}

.intro {
  max-width: 760px;
  min-height: 100%;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 40px 0;
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.intro-badge {
  align-self: flex-start;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 999px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 12px;
  font-weight: 600;
}

.intro-title {
  margin: 16px 0 10px;
  font-size: 32px;
  line-height: 1.2;
  font-weight: 650;
  letter-spacing: -0.03em;
  color: var(--text-primary);
}

.intro-sub {
  margin: 0 0 28px;
  max-width: 640px;
  font-size: 15px;
  line-height: 1.7;
  color: var(--text-secondary);
}

.examples {
  display: flex;
  flex-direction: column;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  overflow: hidden;
}

.example {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 15px 18px;
  border: 0;
  border-bottom: 1px solid var(--hairline);
  background: transparent;
  color: var(--text-primary);
  font: inherit;
  font-size: 14px;
  text-align: left;
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease-out);
}

.example:last-child {
  border-bottom: 0;
}

.example:hover {
  background: var(--bg-hover);
}

.example-kind {
  width: 40px;
  font-size: 12px;
  color: var(--text-tertiary);
}

.example-goal {
  flex: 1;
}

.example-go {
  color: var(--text-tertiary);
  transition: transform var(--dur-fast) var(--ease-spring);
}

.example:hover .example-go {
  transform: translateX(3px);
  color: var(--accent);
}

/* 执行视图 */
.run {
  max-width: 860px;
  margin: 0 auto;
  padding: 28px 0 24px;
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.goal-card {
  position: relative;
  overflow: hidden;
  padding: 18px 20px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  animation: liquid-fade-in-up var(--dur-base) var(--ease-spring) both;
}

.goal-top {
  display: flex;
  align-items: center;
  gap: 8px;
}

.phase-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 24px;
  padding: 0 10px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  background: var(--bg-inset);
  color: var(--text-secondary);
}

.phase-chip.planning,
.phase-chip.running {
  background: var(--accent-soft);
  color: var(--accent);
}

.phase-chip.waiting {
  background: var(--warning-soft);
  color: var(--warning);
}

.phase-chip.done {
  background: var(--success-soft);
  color: var(--success);
}

.phase-chip.error,
.phase-chip.blocked {
  background: var(--danger-soft);
  color: var(--danger);
}

.chip-spinner {
  width: 10px;
  height: 10px;
  border: 1.5px solid currentColor;
  border-right-color: transparent;
  border-radius: 50%;
  animation: rotate 0.8s linear infinite;
}

.meta-chip {
  height: 24px;
  display: inline-flex;
  align-items: center;
  padding: 0 8px;
  border: 1px solid var(--hairline);
  border-radius: 6px;
  font-size: 11.5px;
  color: var(--text-secondary);
}

.goal-time {
  margin-left: auto;
  font-size: 13px;
  color: var(--text-tertiary);
}

.goal-text {
  margin: 14px 0 0;
  font-size: 20px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.goal-stats {
  display: flex;
  gap: 28px;
  margin-top: 16px;
  padding-top: 14px;
  border-top: 1px solid var(--hairline);
}

.goal-stats > div {
  display: flex;
  align-items: baseline;
  gap: 6px;
}

.goal-stats b {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-primary);
}

.goal-stats span {
  font-size: 12px;
  color: var(--text-tertiary);
}

.progress-line {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  height: 2px;
  overflow: hidden;
}

.progress-line i {
  position: absolute;
  width: 35%;
  height: 100%;
  background: linear-gradient(90deg, transparent, var(--accent), transparent);
  animation: sweep 1.6s var(--ease-out) infinite;
}

@keyframes sweep {
  from {
    left: -35%;
  }
  to {
    left: 100%;
  }
}

.alert-card {
  display: flex;
  gap: 10px;
  padding: 14px 16px;
  border-radius: var(--radius-md);
  background: var(--danger-soft);
  color: var(--danger);
}

.alert-card p {
  margin: 4px 0 0;
  color: var(--text-secondary);
  font-size: 13px;
}

/* 确认 */
.confirm-card {
  padding: 16px 18px;
  border: 1px solid color-mix(in srgb, var(--warning) 40%, transparent);
  border-radius: var(--radius-lg);
  background: color-mix(in srgb, var(--warning) 7%, var(--bg-raised));
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.confirm-head {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--warning);
  font-size: 14px;
}

.confirm-id {
  margin-left: auto;
  font-size: 11.5px;
  color: var(--text-tertiary);
}

.confirm-q {
  margin: 0;
  font-size: 14px;
  color: var(--text-primary);
}

.confirm-actions {
  display: flex;
  gap: 8px;
}

.btn {
  height: 34px;
  padding: 0 14px;
  border-radius: 10px;
  font: inherit;
  font-size: 13.5px;
  font-weight: 550;
  cursor: pointer;
  transition:
    transform var(--dur-fast) var(--ease-spring),
    background var(--dur-fast) var(--ease-out);
}

.btn:active {
  transform: scale(0.98);
}

.btn.solid {
  border: 0;
  background: var(--solid-bg);
  color: var(--solid-fg);
}

.btn.solid:disabled {
  opacity: 0.4;
  cursor: default;
}

.btn.ghost {
  border: 1px solid var(--hairline-strong);
  background: transparent;
  color: var(--text-primary);
}

.btn.ghost:hover {
  background: var(--bg-hover);
}

/* 区块 */
.block {
  padding: 18px 20px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  animation: liquid-fade-in-up var(--dur-base) var(--ease-spring) both;
}

.block-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.block-head h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.block-meta {
  font-size: 12px;
  color: var(--text-tertiary);
}

/* 计划层级 */
.levels {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.level {
  position: relative;
  display: flex;
  gap: 14px;
}

.level:not(:last-child)::before {
  content: '';
  position: absolute;
  left: 11px;
  top: 26px;
  bottom: -12px;
  width: 1px;
  background: var(--hairline-strong);
}

.level-no {
  width: 23px;
  height: 23px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  margin-top: 10px;
  border-radius: 50%;
  border: 1px solid var(--hairline-strong);
  background: var(--bg-raised);
  font-size: 11px;
  color: var(--text-secondary);
}

.level-steps {
  flex: 1;
  min-width: 0;
  display: grid;
  gap: 10px;
}

.level-steps.parallel {
  grid-template-columns: 1fr 1fr;
}

.step {
  padding: 12px 14px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--bg-inset);
  transition:
    border-color var(--dur-base) var(--ease-out),
    background var(--dur-base) var(--ease-out);
}

.step.completed {
  border-color: color-mix(in srgb, var(--success) 30%, transparent);
}

.step.failed {
  border-color: color-mix(in srgb, var(--danger) 40%, transparent);
}

.step-top {
  display: flex;
  align-items: center;
  gap: 8px;
}

.step-icon {
  width: 18px;
  height: 18px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  flex-shrink: 0;
}

.step.completed .step-icon {
  background: var(--success);
  color: #fff;
}

.step.failed .step-icon {
  background: var(--danger);
  color: #fff;
}

.step-ring {
  width: 12px;
  height: 12px;
  border-radius: 50%;
  border: 1.5px dashed var(--text-tertiary);
}

.step-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.tag {
  padding: 1px 6px;
  border-radius: 5px;
  background: var(--bg-hover);
  font-size: 11px;
  color: var(--text-secondary);
}

.tag.warn {
  background: var(--warning-soft);
  color: var(--warning);
}

.step-desc {
  margin: 6px 0 0 26px;
  font-size: 12.5px;
  line-height: 1.6;
  color: var(--text-secondary);
}

.step-meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin: 8px 0 0 26px;
}

.tool {
  padding: 1px 7px;
  border-radius: 5px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 11px;
}

.deps {
  font-size: 11px;
  color: var(--text-tertiary);
}

/* 轨迹 */
.trace {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.trace li {
  display: flex;
  align-items: baseline;
  gap: 12px;
  font-size: 13px;
  animation: liquid-fade-in-up var(--dur-base) var(--ease-spring) both;
}

.trace-tag {
  width: 40px;
  flex-shrink: 0;
  padding: 2px 0;
  border-radius: 5px;
  text-align: center;
  font-size: 11px;
  font-weight: 600;
}

.trace-tag.observe {
  background: rgba(100, 210, 255, 0.14);
  color: #3fb7e6;
}

.trace-tag.think {
  background: rgba(255, 197, 107, 0.16);
  color: #d99a2b;
}

.trace-tag.act {
  background: var(--accent-soft);
  color: var(--accent);
}

.trace-tag.check {
  background: rgba(191, 90, 242, 0.14);
  color: #b26ae0;
}

.trace-tag.human {
  background: var(--success-soft);
  color: var(--success);
}

.trace-text {
  color: var(--text-secondary);
  line-height: 1.6;
}

/* 输出 */
.output-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.act {
  width: 28px;
  height: 28px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-tertiary);
  cursor: pointer;
}

.act:hover {
  background: var(--bg-hover);
  color: var(--text-primary);
}

.output-body {
  font-size: 14.5px;
  line-height: 1.75;
}

/* ── 输入 ── */
.composer-wrap {
  padding: 8px 28px 18px;
}

.composer {
  max-width: 860px;
  margin: 0 auto;
  padding: 12px 12px 10px 16px;
  border: 1px solid var(--hairline-strong);
  border-radius: 22px;
  background: var(--bg-raised);
  box-shadow: var(--shadow-md);
}

.composer:focus-within {
  border-color: color-mix(in srgb, var(--accent) 45%, var(--hairline-strong));
  box-shadow:
    var(--shadow-md),
    0 0 0 4px var(--accent-soft);
}

.composer textarea {
  width: 100%;
  min-height: 26px;
  resize: none;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--text-primary);
  font: inherit;
  font-size: 15px;
  line-height: 1.6;
}

.composer textarea::placeholder {
  color: var(--text-tertiary);
}

.composer-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
}

.kb-select {
  width: 200px;
}

.composer-hint {
  flex: 1;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-quaternary);
}

.send {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: var(--solid-bg);
  color: var(--solid-fg);
  cursor: pointer;
}

.send:disabled {
  opacity: 0.28;
  cursor: default;
}

@media (max-width: 1000px) {
  .history {
    display: none;
  }

  .level-steps.parallel {
    grid-template-columns: 1fr;
  }
}
</style>
