<template>
  <div class="page-container dash">
    <PageHeader eyebrow="洞察" title="数据大屏" subtitle="问答、知识库与工具调用的实时运行概览">
      <el-segmented v-model="timeRange" :options="rangeOptions" @change="loadData" />
      <button class="icon-btn" :class="{ spinning: loading }" title="刷新" @click="loadData">
        <el-icon size="15"><Refresh /></el-icon>
      </button>
    </PageHeader>

    <!-- 核心指标 -->
    <section class="kpis">
      <article v-for="(m, i) in metrics" :key="m.label" class="kpi" :style="{ animationDelay: `${i * 60}ms` }">
        <div class="kpi-top">
          <span class="kpi-label">{{ m.label }}</span>
          <el-icon size="15" class="kpi-icon"><component :is="m.icon" /></el-icon>
        </div>
        <div class="kpi-value mono"><count-up :end-val="m.value" :duration="1.1" /></div>
        <div class="kpi-foot">
          <span v-if="m.trend !== 0" class="trend" :class="m.trend > 0 ? 'up' : 'down'">
            {{ m.trend > 0 ? '↑' : '↓' }} {{ Math.abs(m.trend) }}%
          </span>
          <span class="kpi-cmp">较上一周期</span>
        </div>
      </article>
    </section>

    <!-- 趋势 + 质量 -->
    <section class="row">
      <article class="panel grow">
        <header class="panel-head">
          <div>
            <h3>问答量趋势</h3>
            <p>{{ rangeText }}内每日用户提问数</p>
          </div>
          <span class="panel-meta mono">峰值 {{ peak }}</span>
        </header>
        <div ref="trendChartRef" class="chart" />
      </article>

      <article class="panel quality">
        <header class="panel-head">
          <div>
            <h3>回答质量</h3>
            <p>来自用户反馈与检索日志</p>
          </div>
        </header>
        <div class="q-main">
          <div class="q-stat">
            <span class="q-num mono">{{ satisfactionPct }}<small>%</small></span>
            <span class="q-label">用户满意度</span>
            <div class="q-bar"><i :style="{ width: `${satisfactionPct}%` }" class="ok" /></div>
          </div>
          <div class="q-stat">
            <span class="q-num mono">{{ fallbackPct }}<small>%</small></span>
            <span class="q-label">检索兜底率</span>
            <div class="q-bar">
              <i :style="{ width: `${Math.max(fallbackPct, 2)}%` }" :class="fallbackPct > 30 ? 'bad' : 'warn'" />
            </div>
          </div>
        </div>
        <div class="q-grid">
          <div>
            <b class="mono">{{ data?.feedbackStats?.useful ?? 0 }}</b
            ><span>有用反馈</span>
          </div>
          <div>
            <b class="mono">{{ data?.feedbackStats?.useless ?? 0 }}</b
            ><span>无用反馈</span>
          </div>
          <div>
            <b class="mono">{{ data?.fallbackStats?.normal ?? 0 }}</b
            ><span>正常检索</span>
          </div>
          <div>
            <b class="mono">{{ data?.fallbackStats?.fallback ?? 0 }}</b
            ><span>兜底响应</span>
          </div>
        </div>
      </article>
    </section>

    <!-- 分布 -->
    <section class="row three">
      <article class="panel">
        <header class="panel-head">
          <div>
            <h3>工具调用分布</h3>
            <p>Agent 调用的 MCP / 内置工具</p>
          </div>
        </header>
        <ul class="bars">
          <li v-for="t in tools" :key="t.name">
            <div class="bar-label">
              <span class="mono">{{ t.name }}</span>
              <span class="bar-val mono">{{ t.value.toLocaleString() }}</span>
            </div>
            <div class="bar-track"><i :style="{ width: `${(t.value / toolMax) * 100}%` }" /></div>
          </li>
          <li v-if="!tools.length" class="empty">暂无数据</li>
        </ul>
      </article>

      <article class="panel">
        <header class="panel-head">
          <div>
            <h3>知识库分类</h3>
            <p>按分类统计的文档数</p>
          </div>
        </header>
        <ul class="bars">
          <li v-for="c in categories" :key="c.name">
            <div class="bar-label">
              <span>{{ c.name }}</span>
              <span class="bar-val mono">{{ c.value }}</span>
            </div>
            <div class="bar-track"><i class="alt" :style="{ width: `${(c.value / catMax) * 100}%` }" /></div>
          </li>
          <li v-if="!categories.length" class="empty">暂无数据</li>
        </ul>
      </article>

      <article class="panel">
        <header class="panel-head">
          <div>
            <h3>热门知识库</h3>
            <p>按检索命中次数排序</p>
          </div>
        </header>
        <ol class="rank">
          <li v-for="(kb, i) in hotKbList" :key="kb.kbId">
            <span class="rank-no mono" :class="{ top: i < 3 }">{{ i + 1 }}</span>
            <span class="rank-name">{{ kb.kbName }}</span>
            <span class="rank-val mono">{{ kb.queryCount }}</span>
          </li>
          <li v-if="!hotKbList.length" class="empty">暂无数据</li>
        </ol>
      </article>
    </section>

    <!-- 关键词 -->
    <section class="panel">
      <header class="panel-head">
        <div>
          <h3>热门关键词</h3>
          <p>用户提问中出现频次最高的术语</p>
        </div>
      </header>
      <div class="cloud">
        <span
          v-for="kw in hotKeywords"
          :key="kw.name"
          class="kw"
          :style="{ '--w': kw.value / (hotKeywords[0]?.value || 1) }"
        >
          {{ kw.name }}<small class="mono">{{ kw.value }}</small>
        </span>
        <span v-if="!hotKeywords.length" class="empty">暂无数据</span>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, onUnmounted, nextTick, watch } from 'vue'
import { Refresh, ChatRound, Collection, User, TrendCharts } from '@element-plus/icons-vue'
import * as echarts from 'echarts/core'
import { LineChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { statsApi, type DashboardData } from '@/api/stats'
import { useThemeStore } from '@/stores/theme'
import PageHeader from '@/components/shell/PageHeader.vue'

echarts.use([LineChart, GridComponent, TooltipComponent, CanvasRenderer])

const loading = ref(false)
const timeRange = ref('week')
const rangeOptions = [
  { label: '今日', value: 'today' },
  { label: '7 天', value: 'week' },
  { label: '30 天', value: 'month' },
]
const rangeText = computed(() => ({ today: '24 小时', week: '近 7 天', month: '近 30 天' })[timeRange.value])

const data = ref<DashboardData | null>(null)
const trendChartRef = ref<HTMLElement>()
let trendChart: echarts.ECharts | null = null
const themeStore = useThemeStore()

const metrics = computed(() => [
  {
    label: '累计问答',
    value: data.value?.totalMessages ?? 0,
    icon: ChatRound,
    trend: data.value?.trends?.totalMessages ?? 0,
  },
  {
    label: '知识库',
    value: data.value?.totalKnowledge ?? 0,
    icon: Collection,
    trend: data.value?.trends?.totalKnowledge ?? 0,
  },
  { label: '用户', value: data.value?.totalUsers ?? 0, icon: User, trend: data.value?.trends?.totalUsers ?? 0 },
  {
    label: '周期内问答',
    value: data.value?.periodMessages ?? 0,
    icon: TrendCharts,
    trend: data.value?.trends?.periodMessages ?? 0,
  },
])

const satisfactionPct = computed(() => {
  const s = data.value?.feedbackStats
  if (!s) return 0
  const t = s.useful + s.useless
  return t > 0 ? Math.round((s.useful / t) * 1000) / 10 : 0
})

const fallbackPct = computed(() => {
  const f = data.value?.fallbackStats
  if (!f || !f.total) return 0
  return Math.round((f.fallback / f.total) * 1000) / 10
})

const tools = computed(() => [...(data.value?.toolDistribution || [])].sort((a, b) => b.value - a.value))
const toolMax = computed(() => tools.value[0]?.value || 1)
const categories = computed(() => [...(data.value?.categoryDistribution || [])].sort((a, b) => b.value - a.value))
const catMax = computed(() => categories.value[0]?.value || 1)
const hotKbList = computed(() => [...(data.value?.hotKb || [])].sort((a, b) => b.queryCount - a.queryCount).slice(0, 8))
const hotKeywords = computed(() => data.value?.hotKeywords || [])
const peak = computed(() => Math.max(0, ...(data.value?.dailyTrend || []).map((d) => d.count)))

const loadData = async () => {
  loading.value = true
  try {
    data.value = await statsApi.getDashboard(timeRange.value)
  } catch (e) {
    console.error('Dashboard 数据加载失败:', e)
    data.value = null
  } finally {
    loading.value = false
  }
  await nextTick()
  renderTrend()
}

const css = (name: string) => getComputedStyle(document.documentElement).getPropertyValue(name).trim()

const renderTrend = () => {
  if (!trendChartRef.value) return
  if (!trendChart) trendChart = echarts.init(trendChartRef.value, null, { renderer: 'canvas' })
  const raw = data.value?.dailyTrend || []
  const accent = css('--accent')
  const grid = css('--hairline')
  const label = css('--text-tertiary')
  trendChart.setOption(
    {
      backgroundColor: 'transparent',
      grid: { left: 8, right: 8, top: 16, bottom: 4, containLabel: true },
      xAxis: {
        type: 'category',
        data: raw.map((d) => d.date.slice(5)),
        boundaryGap: false,
        axisLine: { show: false },
        axisTick: { show: false },
        axisLabel: { color: label, fontSize: 11, margin: 12 },
      },
      yAxis: {
        type: 'value',
        splitNumber: 4,
        splitLine: { lineStyle: { color: grid } },
        axisLabel: { color: label, fontSize: 11 },
      },
      tooltip: {
        trigger: 'axis',
        backgroundColor: css('--bg-elevated'),
        borderColor: css('--hairline-strong'),
        textStyle: { color: css('--text-primary'), fontSize: 12 },
        axisPointer: { lineStyle: { color: css('--hairline-strong') } },
        extraCssText: 'border-radius: 10px; box-shadow: 0 12px 32px rgba(0,0,0,.25);',
      },
      series: [
        {
          type: 'line',
          name: '提问数',
          data: raw.map((d) => d.count),
          smooth: 0.35,
          symbol: 'circle',
          symbolSize: 7,
          showSymbol: false,
          lineStyle: { color: accent, width: 2.5 },
          itemStyle: { color: accent, borderColor: css('--bg-raised'), borderWidth: 2 },
          areaStyle: {
            color: new echarts.graphic.LinearGradient(0, 0, 0, 1, [
              { offset: 0, color: `${accent}55` },
              { offset: 1, color: `${accent}00` },
            ]),
          },
        },
      ],
    },
    true
  )
}

const onResize = () => trendChart?.resize()

watch(
  () => themeStore.isDark,
  () => nextTick(renderTrend)
)

onMounted(() => {
  loadData()
  window.addEventListener('resize', onResize)
})

onUnmounted(() => {
  window.removeEventListener('resize', onResize)
  trendChart?.dispose()
})
</script>

<style scoped>
.icon-btn {
  width: 32px;
  height: 32px;
  display: grid;
  place-items: center;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-sm);
  background: var(--bg-raised);
  color: var(--text-secondary);
  cursor: pointer;
}

.icon-btn:hover {
  color: var(--text-primary);
}

.icon-btn.spinning .el-icon {
  animation: rotate 0.9s linear infinite;
}

/* KPI */
.kpis {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
  margin-bottom: 12px;
}

.kpi {
  padding: 16px 18px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.kpi-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  color: var(--text-secondary);
  font-size: 13px;
}

.kpi-icon {
  color: var(--text-tertiary);
}

.kpi-value {
  margin: 10px 0 8px;
  font-size: 32px;
  font-weight: 600;
  letter-spacing: -0.03em;
  color: var(--text-primary);
}

.kpi-foot {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
}

.trend {
  padding: 1px 6px;
  border-radius: 6px;
  font-weight: 600;
}

.trend.up {
  background: var(--success-soft);
  color: var(--success);
}

.trend.down {
  background: var(--danger-soft);
  color: var(--danger);
}

.kpi-cmp {
  color: var(--text-tertiary);
}

/* 面板 */
.row {
  display: grid;
  grid-template-columns: minmax(0, 1fr) 340px;
  gap: 12px;
  margin-bottom: 12px;
}

.row.three {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.panel {
  padding: 18px 20px 20px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  min-width: 0;
}

.panel-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: 14px;
}

.panel-head h3 {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.panel-head p {
  margin: 3px 0 0;
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.panel-meta {
  font-size: 12px;
  color: var(--text-tertiary);
}

.panel.grow {
  display: flex;
  flex-direction: column;
}

.chart {
  flex: 1;
  min-height: 260px;
}

/* 质量 */
.q-main {
  display: flex;
  flex-direction: column;
  gap: 18px;
  margin-bottom: 18px;
}

.q-stat {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.q-num {
  font-size: 30px;
  font-weight: 600;
  letter-spacing: -0.03em;
  color: var(--text-primary);
}

.q-num small {
  font-size: 15px;
  margin-left: 2px;
  color: var(--text-tertiary);
}

.q-label {
  font-size: 12.5px;
  color: var(--text-secondary);
}

.q-bar,
.bar-track {
  height: 6px;
  margin-top: 6px;
  border-radius: 999px;
  background: var(--bg-inset);
  overflow: hidden;
}

.q-bar i,
.bar-track i {
  display: block;
  height: 100%;
  border-radius: inherit;
  transition: width 0.9s var(--ease-spring);
}

.q-bar .ok {
  background: var(--success);
}

.q-bar .warn {
  background: var(--warning);
}

.q-bar .bad {
  background: var(--danger);
}

.q-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px;
}

.q-grid > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--bg-inset);
}

.q-grid b {
  font-size: 17px;
  font-weight: 600;
  color: var(--text-primary);
}

.q-grid span {
  font-size: 11.5px;
  color: var(--text-tertiary);
}

/* 条形 */
.bars {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.bar-label {
  display: flex;
  justify-content: space-between;
  font-size: 13px;
  color: var(--text-secondary);
}

.bar-val {
  color: var(--text-primary);
  font-size: 12.5px;
}

.bar-track i {
  background: linear-gradient(90deg, #ffc56b, var(--accent));
}

.bar-track i.alt {
  background: var(--text-secondary);
  opacity: 0.55;
}

/* 排行 */
.rank {
  margin: 0;
  padding: 0;
  list-style: none;
}

.rank li {
  display: flex;
  align-items: center;
  gap: 12px;
  height: 38px;
  border-bottom: 1px solid var(--hairline);
  font-size: 13px;
}

.rank li:last-child {
  border-bottom: 0;
}

.rank-no {
  width: 22px;
  height: 22px;
  display: grid;
  place-items: center;
  border-radius: 6px;
  background: var(--bg-inset);
  font-size: 11.5px;
  color: var(--text-tertiary);
}

.rank-no.top {
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 600;
}

.rank-name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  color: var(--text-primary);
}

.rank-val {
  color: var(--text-secondary);
  font-size: 12.5px;
}

/* 关键词 */
.cloud {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.kw {
  display: inline-flex;
  align-items: baseline;
  gap: 6px;
  padding: 6px 12px;
  border: 1px solid var(--hairline);
  border-radius: 999px;
  background: color-mix(in srgb, var(--accent) calc(var(--w) * 16%), var(--bg-inset));
  color: var(--text-primary);
  font-size: calc(12.5px + var(--w) * 4px);
}

.kw small {
  font-size: 11px;
  color: var(--text-tertiary);
}

.empty {
  color: var(--text-tertiary);
  font-size: 13px;
}

@media (max-width: 1200px) {
  .kpis {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .row,
  .row.three {
    grid-template-columns: 1fr;
  }
}
</style>
