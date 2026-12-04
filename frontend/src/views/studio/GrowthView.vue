<template>
  <div class="page-container">
    <PageHeader
      eyebrow="Insight · Growth"
      title="成长画像"
      subtitle="基于你的提问、反馈、任务与笔记自动生成；同步到记忆后，后续回答会参考你的偏好。"
    >
      <div class="seg">
        <button v-for="d in ranges" :key="d" :class="{ on: days === d }" @click="setDays(d)">{{ d }} 天</button>
      </div>
      <el-button :icon="Refresh" :loading="loading" @click="load" />
    </PageHeader>

    <div v-if="loading && !profile" v-loading="true" class="placeholder" />

    <template v-else-if="profile">
      <div v-if="isEmpty" class="fg-panel onboarding">
        <el-icon><Medal /></el-icon>
        <div>
          <h3>画像还在积累中</h3>
          <p>
            最近 {{ profile.days }} 天还没有提问或任务记录。去问几个问题、跑一个 Craft 任务，这里就会长出你的学习轨迹。
          </p>
        </div>
        <el-button type="primary" @click="router.push('/chat')">去提问</el-button>
      </div>

      <!-- KPI -->
      <div class="kpis">
        <div v-for="k in kpis" :key="k.label" class="kpi">
          <span class="kpi-label">{{ k.label }}</span>
          <strong class="kpi-value">{{ k.value }}</strong>
          <span class="fg-meta">{{ k.sub }}</span>
        </div>
      </div>

      <div class="grid">
        <!-- 活跃热力图 -->
        <section class="fg-panel span-2">
          <div class="fg-panel-head">
            <div>
              <h3>活跃度</h3>
              <p>每格一天 · 提问 + 任务次数</p>
            </div>
            <div class="legend">
              <span>少</span>
              <i v-for="l in 5" :key="l" class="cell" :data-l="l - 1" />
              <span>多</span>
            </div>
          </div>
          <div class="heatmap" :style="{ gridTemplateColumns: `repeat(${weeks.length}, var(--cell))` }">
            <div v-for="(w, wi) in weeks" :key="wi" class="week">
              <el-tooltip v-for="(d, di) in w" :key="di" :disabled="!d" placement="top" :show-after="150">
                <template #content>{{ d?.date }} · 提问 {{ d?.questions }} · 任务 {{ d?.crafts }}</template>
                <i class="cell" :class="{ blank: !d }" :data-l="d ? level(d.questions + d.crafts) : 0" />
              </el-tooltip>
            </div>
          </div>
        </section>

        <!-- 时段 -->
        <section class="fg-panel">
          <div class="fg-panel-head">
            <div>
              <h3>活跃时段</h3>
              <p>{{ peakHourText }}</p>
            </div>
          </div>
          <div class="hours">
            <el-tooltip
              v-for="(v, h) in profile.hourDistribution"
              :key="h"
              :content="`${h}:00 · ${v} 次`"
              placement="top"
              :show-after="150"
            >
              <div class="hour">
                <i
                  :style="{ height: `${hourMax ? Math.max(4, (v / hourMax) * 100) : 4}%` }"
                  :class="{ peak: v === hourMax && v > 0 }"
                />
              </div>
            </el-tooltip>
          </div>
          <div class="hour-axis fg-meta"><span>0</span><span>6</span><span>12</span><span>18</span><span>23</span></div>
        </section>

        <!-- 关注主题 -->
        <section class="fg-panel span-2">
          <div class="fg-panel-head">
            <div>
              <h3>关注主题</h3>
              <p>从你的提问中提取的高频词</p>
            </div>
          </div>
          <div v-if="profile.topics.length" class="topics">
            <span
              v-for="t in profile.topics"
              :key="t.name"
              class="topic"
              :style="{ fontSize: `${topicSize(t.count)}px`, opacity: topicOpacity(t.count) }"
            >
              {{ t.name }}<small>{{ t.count }}</small>
            </span>
          </div>
          <p v-else class="none">暂无足够的提问数据</p>
        </section>

        <!-- 质量 -->
        <section class="fg-panel">
          <div class="fg-panel-head">
            <div>
              <h3>回答质量</h3>
              <p>{{ profile.quality.answers }} 条回答</p>
            </div>
          </div>
          <div class="quality">
            <div class="ring" :style="{ '--p': `${(profile.quality.satisfaction ?? 0) * 100}%` }">
              <strong>{{
                profile.quality.satisfaction == null ? '—' : `${Math.round(profile.quality.satisfaction * 100)}%`
              }}</strong>
              <span>满意度</span>
            </div>
            <ul class="q-list">
              <li>
                <span>点赞</span><strong>{{ profile.quality.likes }}</strong>
              </li>
              <li>
                <span>点踩</span><strong>{{ profile.quality.dislikes }}</strong>
              </li>
              <li>
                <span>降级回答</span><strong>{{ profile.quality.fallbacks }}</strong>
              </li>
              <li>
                <span>任务评分</span
                ><strong>{{
                  profile.quality.avgCraftRating == null ? '—' : profile.quality.avgCraftRating.toFixed(1)
                }}</strong>
              </li>
            </ul>
          </div>
        </section>

        <!-- 偏好格式 -->
        <section class="fg-panel">
          <div class="fg-panel-head">
            <div>
              <h3>偏好格式</h3>
              <p>你常要求的回答形式</p>
            </div>
          </div>
          <ul v-if="profile.formats.length" class="bars">
            <li v-for="f in profile.formats" :key="f.name">
              <span>{{ f.name }}</span>
              <div class="bar"><i :style="{ width: `${(f.count / formatMax) * 100}%` }" /></div>
              <strong class="mono">{{ f.count }}</strong>
            </li>
          </ul>
          <p v-else class="none">还没有明显的格式偏好</p>
        </section>

        <!-- 知识库 -->
        <section class="fg-panel">
          <div class="fg-panel-head">
            <div>
              <h3>常用知识库</h3>
              <p>回答引用最多的来源</p>
            </div>
          </div>
          <ul v-if="profile.knowledgeBases.length" class="bars">
            <li v-for="k in profile.knowledgeBases" :key="k.kbId">
              <span class="ellipsis">{{ k.name }}</span>
              <div class="bar"><i :style="{ width: `${(k.count / kbMax) * 100}%` }" /></div>
              <strong class="mono">{{ k.count }}</strong>
            </li>
          </ul>
          <p v-else class="none">回答中还没有引用知识库</p>
        </section>

        <!-- 沉淀 -->
        <section class="fg-panel">
          <div class="fg-panel-head">
            <div>
              <h3>知识沉淀</h3>
              <p>累计资产</p>
            </div>
          </div>
          <div class="assets">
            <button v-for="a in assets" :key="a.label" class="asset" @click="router.push(a.to)">
              <el-icon><component :is="a.icon" /></el-icon>
              <strong>{{ a.value }}</strong>
              <span>{{ a.label }}</span>
            </button>
          </div>
        </section>

        <!-- 知识盲区 -->
        <section class="fg-panel span-3">
          <div class="fg-panel-head">
            <div>
              <h3>知识盲区</h3>
              <p>没答好或被点踩的问题，值得补资料或换个问法</p>
            </div>
          </div>
          <ul v-if="profile.gaps.length" class="gaps">
            <li v-for="(g, i) in profile.gaps" :key="i">
              <span class="pill-tag" :class="g.reason">{{ g.reason === 'fallback' ? '未能回答' : '被点踩' }}</span>
              <span class="gap-q">{{ g.question }}</span>
              <span class="fg-meta">{{ formatRelative(g.time) }}</span>
              <el-button link type="primary" @click="router.push({ path: '/chat', query: { new: '1', q: g.question } })"
                >重新提问</el-button
              >
            </li>
          </ul>
          <p v-else class="none">太好了，最近没有明显的盲区</p>
        </section>

        <!-- AI 洞察 -->
        <section class="fg-panel span-3 insight">
          <div class="fg-panel-head">
            <div>
              <h3>AI 洞察</h3>
              <p>由模型基于以上统计生成学习建议；同步到记忆后，任务指挥会据此调整回答风格</p>
            </div>
            <div class="insight-actions">
              <el-button :icon="MagicStick" :loading="insightLoading" :disabled="isEmpty" @click="generateInsight"
                >生成洞察</el-button
              >
              <el-button type="primary" :icon="Connection" :loading="syncing" :disabled="isEmpty" @click="syncMemory"
                >同步到记忆</el-button
              >
            </div>
          </div>
          <div v-if="insight" class="md-body" v-html="renderMarkdown(insight)" />
          <div v-if="memory" class="memory">
            <span class="eyebrow">已写入语义记忆</span>
            <p>{{ memory }}</p>
          </div>
          <p v-if="!insight && !memory" class="none">点击「生成洞察」获取个性化建议。</p>
        </section>
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Refresh, Medal, MagicStick, Connection, Notebook, Files, User, Suitcase } from '@element-plus/icons-vue'
import PageHeader from '@/components/shell/PageHeader.vue'
import { growthApi, type GrowthProfile } from '@/api/studio'
import { renderMarkdown, formatRelative } from '@/utils/markdown'

const router = useRouter()
const ranges = [7, 30, 90, 180]
const days = ref(30)
const profile = ref<GrowthProfile | null>(null)
const loading = ref(false)
const insight = ref('')
const insightLoading = ref(false)
const memory = ref('')
const syncing = ref(false)

async function load() {
  loading.value = true
  try {
    profile.value = await growthApi.profile(days.value)
  } finally {
    loading.value = false
  }
}

function setDays(d: number) {
  days.value = d
  insight.value = ''
  load()
}

const isEmpty = computed(
  () => !!profile.value && profile.value.totals.questions === 0 && profile.value.totals.crafts === 0
)

const kpis = computed(() => {
  const p = profile.value!
  const rate = p.totals.crafts ? Math.round((p.totals.craftsCompleted / p.totals.crafts) * 100) : null
  return [
    { label: '提问', value: p.totals.questions, sub: `${p.totals.conversations} 个会话` },
    { label: '任务', value: p.totals.crafts, sub: rate == null ? '尚无任务' : `完成率 ${rate}%` },
    { label: '活跃天数', value: p.activeDays, sub: `近 ${p.days} 天` },
    { label: '连续活跃', value: `${p.currentStreak} 天`, sub: `最长 ${p.longestStreak} 天` },
  ]
})

/** 按周排列的日历格：每列一周（周一到周日），首尾不足的位置留空 */
const weeks = computed(() => {
  const days = profile.value?.activity || []
  if (!days[0]) return []
  const first = new Date(`${days[0].date}T00:00:00`)
  const lead = (first.getDay() + 6) % 7
  const cells: (GrowthProfile['activity'][number] | null)[] = [...Array(lead).fill(null), ...days]
  while (cells.length % 7) cells.push(null)
  const out: (typeof cells)[] = []
  for (let i = 0; i < cells.length; i += 7) out.push(cells.slice(i, i + 7))
  return out
})

const activityMax = computed(() => Math.max(0, ...(profile.value?.activity || []).map((d) => d.questions + d.crafts)))
function level(v: number) {
  if (!v || !activityMax.value) return 0
  return Math.min(4, Math.ceil((v / activityMax.value) * 4))
}

const hourMax = computed(() => Math.max(0, ...(profile.value?.hourDistribution || [])))
const peakHourText = computed(() => {
  const h = profile.value?.hourDistribution || []
  if (!hourMax.value) return '暂无数据'
  const peak = h.indexOf(hourMax.value)
  return `高峰在 ${peak}:00 – ${peak + 1}:00`
})

const topicMax = computed(() => Math.max(1, ...(profile.value?.topics || []).map((t) => t.count)))
const topicMin = computed(() => Math.min(...(profile.value?.topics || [{ count: 1 }]).map((t) => t.count)))
function topicSize(c: number) {
  const span = topicMax.value - topicMin.value || 1
  return Math.round(13 + ((c - topicMin.value) / span) * 13)
}
function topicOpacity(c: number) {
  const span = topicMax.value - topicMin.value || 1
  return 0.55 + ((c - topicMin.value) / span) * 0.45
}

const formatMax = computed(() => Math.max(1, ...(profile.value?.formats || []).map((f) => f.count)))
const kbMax = computed(() => Math.max(1, ...(profile.value?.knowledgeBases || []).map((k) => k.count)))

const assets = computed(() => {
  const t = profile.value!.totals
  return [
    { label: '笔记', value: t.notes, icon: Notebook, to: '/notes' },
    { label: '产出', value: t.outputs, icon: Files, to: '/output-center' },
    { label: 'Agent', value: t.agents, icon: User, to: '/agent-studio' },
    { label: '我的 Skills', value: t.skills, icon: Suitcase, to: '/skills' },
  ]
})

async function generateInsight() {
  insightLoading.value = true
  try {
    insight.value = (await growthApi.insight(days.value)).markdown
  } finally {
    insightLoading.value = false
  }
}

async function syncMemory() {
  await ElMessageBox.confirm(
    '把当前画像摘要写入你的语义记忆（会替换上一次同步的画像）？之后的任务会参考这些偏好。',
    '同步到记忆',
    {
      confirmButtonText: '同步',
    }
  )
  syncing.value = true
  try {
    memory.value = (await growthApi.syncMemory(days.value)).content
    ElMessage.success('已写入记忆')
  } finally {
    syncing.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.seg {
  display: inline-flex;
  padding: 3px;
  border-radius: var(--radius-pill);
  background: var(--bg-raised);
  border: 1px solid var(--hairline);
}

.seg button {
  height: 28px;
  padding: 0 12px;
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--text-secondary);
  font-size: 13px;
  cursor: pointer;
}

.seg button.on {
  background: var(--bg-elevated);
  color: var(--text-primary);
  box-shadow: var(--shadow-sm);
  font-weight: 600;
}

.placeholder {
  height: 400px;
}

.onboarding {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 14px;
}

.onboarding > .el-icon {
  font-size: 32px;
  color: var(--accent);
}

.onboarding div {
  flex: 1;
}

.onboarding h3 {
  margin: 0 0 4px;
  font-size: 15px;
  color: var(--text-primary);
}

.onboarding p {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
}

.kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 14px;
}

.kpi {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 16px 18px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.kpi-label {
  font-size: 13px;
  color: var(--text-secondary);
}

.kpi-value {
  font-size: 28px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.span-2 {
  grid-column: span 2;
}

.span-3 {
  grid-column: span 3;
}

.legend {
  display: flex;
  align-items: center;
  gap: 3px;
  font-size: 11px;
  color: var(--text-tertiary);
}

.heatmap {
  --cell: 16px;
  display: grid;
  gap: 4px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.week {
  display: grid;
  grid-template-rows: repeat(7, var(--cell));
  gap: 4px;
}

.cell {
  display: block;
  width: var(--cell);
  height: var(--cell);
  border-radius: 4px;
  background: var(--bg-surface);
  border: 1px solid var(--hairline);
}

.legend .cell {
  width: 11px;
  height: 11px;
  border-radius: 3px;
}

.cell.blank {
  visibility: hidden;
}

.cell[data-l='1'] {
  background: color-mix(in srgb, var(--accent) 25%, transparent);
  border-color: transparent;
}

.cell[data-l='2'] {
  background: color-mix(in srgb, var(--accent) 50%, transparent);
  border-color: transparent;
}

.cell[data-l='3'] {
  background: color-mix(in srgb, var(--accent) 75%, transparent);
  border-color: transparent;
}

.cell[data-l='4'] {
  background: var(--accent);
  border-color: transparent;
}

.hours {
  display: grid;
  grid-template-columns: repeat(24, 1fr);
  gap: 2px;
  height: 120px;
  align-items: end;
}

.hour {
  height: 100%;
  display: flex;
  align-items: flex-end;
}

.hour i {
  width: 100%;
  border-radius: 3px 3px 1px 1px;
  background: color-mix(in srgb, var(--accent) 35%, transparent);
  transition: height var(--dur-slow) var(--ease-spring);
}

.hour i.peak {
  background: var(--accent);
}

.hour-axis {
  display: flex;
  justify-content: space-between;
  margin-top: 6px;
}

.topics {
  display: flex;
  flex-wrap: wrap;
  align-items: baseline;
  gap: 8px 16px;
}

.topic {
  font-weight: 600;
  color: var(--text-primary);
  letter-spacing: -0.01em;
}

.topic small {
  margin-left: 3px;
  font-family: var(--font-mono);
  font-size: 10.5px;
  font-weight: 400;
  color: var(--text-tertiary);
}

.quality {
  display: flex;
  align-items: center;
  gap: 20px;
}

.ring {
  --p: 0%;
  width: 104px;
  height: 104px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  border-radius: 50%;
  background:
    radial-gradient(closest-side, var(--bg-raised) 78%, transparent 79%),
    conic-gradient(var(--success) var(--p), var(--bg-surface) 0);
}

.ring strong {
  font-size: 22px;
  font-weight: 650;
  color: var(--text-primary);
}

.ring span {
  font-size: 11px;
  color: var(--text-tertiary);
}

.q-list {
  flex: 1;
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 8px;
}

.q-list li {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: var(--text-secondary);
}

.q-list strong {
  color: var(--text-primary);
  font-weight: 600;
}

.bars {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 10px;
}

.bars li {
  display: grid;
  grid-template-columns: 84px 1fr 28px;
  align-items: center;
  gap: 10px;
  font-size: 13px;
  color: var(--text-secondary);
}

.bars strong {
  text-align: right;
  color: var(--text-primary);
  font-size: 12px;
}

.bar {
  height: 8px;
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  overflow: hidden;
}

.bar i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--accent);
  transition: width var(--dur-slow) var(--ease-spring);
}

.ellipsis {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.assets {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
}

.asset {
  display: grid;
  grid-template-columns: auto 1fr;
  grid-template-rows: auto auto;
  column-gap: 10px;
  align-items: center;
  padding: 10px 12px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  text-align: left;
  cursor: pointer;
}

.asset:hover {
  border-color: var(--accent);
}

.asset .el-icon {
  grid-row: span 2;
  font-size: 18px;
  color: var(--accent);
}

.asset strong {
  font-size: 18px;
  font-weight: 650;
  color: var(--text-primary);
}

.asset span {
  font-size: 12px;
  color: var(--text-tertiary);
}

.gaps {
  list-style: none;
  margin: 0;
  padding: 0;
  display: grid;
  gap: 6px;
}

.gaps li {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 8px 10px;
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-size: 13px;
}

.gap-q {
  flex: 1;
  min-width: 0;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.pill-tag.fallback {
  color: var(--warning);
}

.pill-tag.disliked {
  color: var(--danger);
}

.insight-actions {
  display: flex;
  gap: 8px;
}

.memory {
  margin-top: 14px;
  padding: 12px 14px;
  border-radius: var(--radius-md);
  background: var(--accent-soft);
}

.memory p {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-secondary);
  white-space: pre-wrap;
}

.none {
  margin: 0;
  font-size: 13px;
  color: var(--text-tertiary);
}

@media (max-width: 1100px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .span-3 {
    grid-column: span 2;
  }
}

@media (max-width: 720px) {
  .kpis,
  .grid {
    grid-template-columns: 1fr;
  }

  .span-2,
  .span-3 {
    grid-column: auto;
  }
}
</style>
