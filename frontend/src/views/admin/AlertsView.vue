<template>
  <div class="alerts-view page-container">
    <!-- 页头 -->
    <div class="alerts-header">
      <div>
        <h2 class="page-h2">告警 <span class="gradient-text">中心</span></h2>
        <p class="page-desc">集中展示 Alertmanager 推送的告警事件，支持确认与详情查看</p>
      </div>
      <div class="header-actions">
        <span v-if="lastUpdated" class="last-updated">
          <el-icon size="12"><Clock /></el-icon>
          更新于 {{ lastUpdated }}
        </span>
        <el-button :icon="Refresh" circle size="small" :loading="loading" @click="loadAlerts" />
      </div>
    </div>

    <!-- 统计卡片 -->
    <div class="stats-strip">
      <div
        v-for="stat in stats"
        :key="stat.key"
        class="stat-card"
        :class="[stat.key, { active: isStatActive(stat) }]"
        @click="onStatClick(stat)"
      >
        <div class="stat-icon" :style="{ background: stat.bg, color: stat.color }">
          <el-icon size="18"><component :is="stat.icon" /></el-icon>
        </div>
        <div class="stat-body">
          <div class="stat-value">{{ stat.value }}</div>
          <div class="stat-label">{{ stat.label }}</div>
        </div>
      </div>
    </div>

    <!-- 工具栏 -->
    <div class="toolbar">
      <el-input v-model="searchQuery" placeholder="搜索告警名称 / 摘要 / 详情" clearable class="search-input">
        <template #prefix>
          <el-icon size="14"><Search /></el-icon>
        </template>
      </el-input>

      <el-select v-model="severityFilter" placeholder="全部级别" clearable class="filter-select">
        <el-option value="" label="全部级别" />
        <el-option value="critical" label="严重" />
        <el-option value="warning" label="警告" />
        <el-option value="info" label="提示" />
      </el-select>

      <el-select v-model="sortBy" placeholder="排序" class="filter-select sort-select">
        <el-option value="receivedAt" label="按接收时间" />
        <el-option value="startsAt" label="按开始时间" />
        <el-option value="severity" label="按级别" />
      </el-select>
    </div>

    <!-- 告警卡片列表 -->
    <div v-loading="loading" class="alert-list">
      <template v-if="filteredAlerts.length">
        <transition-group name="alert-card" tag="div">
          <div
            v-for="alert in filteredAlerts"
            :key="alert.fingerprint"
            class="alert-card glass-surface"
            :class="[`severity-${alert.severity?.toLowerCase()}`, { expanded: isExpanded(alert.fingerprint) }]"
            :style="{ '--severity-color': severityMeta(alert.severity).color }"
          >
            <!-- 左侧级别指示条 -->
            <div class="severity-bar" />

            <div class="alert-main">
              <!-- 卡片头部：名称 + 标签 -->
              <div class="alert-header">
                <div class="alert-title-row">
                  <el-icon class="severity-icon" size="18" :color="severityMeta(alert.severity).color">
                    <component :is="severityMeta(alert.severity).icon" />
                  </el-icon>
                  <span class="alert-name" :title="alert.alertName">{{ alert.alertName }}</span>
                </div>
                <div class="alert-tags">
                  <el-tag size="small" :type="statusMeta(alert.status).type" class="status-tag">
                    <el-icon size="11"><component :is="statusMeta(alert.status).icon" /></el-icon>
                    {{ statusMeta(alert.status).label }}
                  </el-tag>
                  <el-tag size="small" :type="severityMeta(alert.severity).type" effect="plain">
                    {{ alert.severity || '未知' }}
                  </el-tag>
                </div>
              </div>

              <!-- 摘要 -->
              <div class="alert-summary" :title="alert.summary">
                {{ alert.summary || '暂无摘要' }}
              </div>

              <!-- 时间概览 -->
              <div class="alert-meta">
                <span class="meta-item" :title="formatTime(alert.startsAt)">
                  <el-icon size="12"><Calendar /></el-icon>
                  开始 {{ relativeTime(alert.startsAt) }}
                </span>
                <span class="meta-item" :title="formatTime(alert.receivedAt)">
                  <el-icon size="12"><Bell /></el-icon>
                  接收 {{ relativeTime(alert.receivedAt) }}
                </span>
              </div>

              <!-- 展开详情 -->
              <div v-show="isExpanded(alert.fingerprint)" class="alert-detail">
                <el-divider />
                <div class="detail-grid">
                  <div class="detail-block">
                    <div class="detail-label">详情</div>
                    <div class="detail-text">{{ alert.description || '—' }}</div>
                  </div>
                  <div class="detail-block">
                    <div class="detail-label">Fingerprint</div>
                    <code class="detail-code">{{ alert.fingerprint }}</code>
                  </div>
                  <div v-if="alert.labels && Object.keys(alert.labels).length" class="detail-block full">
                    <div class="detail-label">Labels</div>
                    <div class="label-list">
                      <el-tag
                        v-for="(value, key) in alert.labels"
                        :key="key"
                        size="small"
                        type="info"
                        effect="plain"
                        class="label-tag"
                        :title="`${key}=${value}`"
                      >
                        {{ key }}={{ value }}
                      </el-tag>
                    </div>
                  </div>
                  <div class="detail-block full">
                    <div class="detail-label">时间线</div>
                    <div class="timeline-row">
                      <span><strong>开始时间：</strong>{{ formatTime(alert.startsAt) }}</span>
                      <span v-if="alert.endsAt"><strong>结束时间：</strong>{{ formatTime(alert.endsAt) }}</span>
                      <span><strong>接收时间：</strong>{{ formatTime(alert.receivedAt) }}</span>
                    </div>
                  </div>
                </div>
              </div>

              <!-- 操作栏 -->
              <div class="alert-footer">
                <button class="detail-toggle" @click="toggleExpand(alert.fingerprint)">
                  <el-icon size="12"><component :is="isExpanded(alert.fingerprint) ? ArrowUp : ArrowDown" /></el-icon>
                  {{ isExpanded(alert.fingerprint) ? '收起详情' : '查看详情' }}
                </button>

                <div class="footer-actions">
                  <el-button
                    v-if="alert.externalURL"
                    link
                    type="info"
                    size="small"
                    :icon="Link"
                    @click="openExternal(alert.externalURL)"
                  >
                    来源
                  </el-button>
                  <el-button
                    type="primary"
                    size="small"
                    :icon="Check"
                    :disabled="alert.status === 'resolved'"
                    @click="ack(alert)"
                  >
                    确认
                  </el-button>
                </div>
              </div>
            </div>
          </div>
        </transition-group>
      </template>

      <el-empty v-else-if="!loading" description="暂无匹配告警" class="empty-state">
        <template #image>
          <div class="empty-illustration">
            <el-icon size="48" color="var(--text-quaternary)"><CircleCheckFilled /></el-icon>
          </div>
        </template>
        <p class="empty-hint">当前筛选条件下没有告警，系统运行平稳 🎉</p>
      </el-empty>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Refresh,
  Check,
  Search,
  Clock,
  Calendar,
  Bell,
  Link,
  ArrowDown,
  ArrowUp,
  WarningFilled,
  Warning,
  InfoFilled,
  CircleCheckFilled,
  CloseBold,
} from '@element-plus/icons-vue'
import { alertApi, type AlertEvent } from '@/api/alert'

const loading = ref(false)
const alerts = ref<AlertEvent[]>([])
const lastUpdated = ref('')
const searchQuery = ref('')
const statusFilter = ref<'all' | 'firing' | 'resolved'>('all')
const severityFilter = ref<string>('')
const sortBy = ref<'receivedAt' | 'startsAt' | 'severity'>('receivedAt')
const expandedSet = ref<Set<string>>(new Set())

// 级别元数据
const severityMap: Record<string, { type: any; icon: any; color: string; weight: number }> = {
  critical: { type: 'danger', icon: WarningFilled, color: 'var(--danger)', weight: 3 },
  warning: { type: 'warning', icon: Warning, color: 'var(--warning)', weight: 2 },
  info: { type: 'info', icon: InfoFilled, color: 'var(--info)', weight: 1 },
}

const severityMeta = (severity?: string) => {
  const key = severity?.toLowerCase() || 'unknown'
  return severityMap[key] || { type: '', icon: InfoFilled, color: 'var(--text-tertiary)', weight: 0 }
}

// 状态元数据
const statusMap: Record<string, { type: any; icon: any; label: string }> = {
  firing: { type: 'danger', icon: WarningFilled, label: '触发中' },
  resolved: { type: 'success', icon: CircleCheckFilled, label: '已恢复' },
}

const statusMeta = (status?: string) => {
  const key = status?.toLowerCase() || 'unknown'
  return statusMap[key] || { type: 'info', icon: InfoFilled, label: status || '未知' }
}

// 统计数据
interface StatItem {
  key: string
  label: string
  value: number
  icon: any
  color: string
  bg: string
  kind: 'status' | 'severity'
}

const stats = computed<StatItem[]>(() => {
  const total = alerts.value.length
  const firing = alerts.value.filter((a) => a.status?.toLowerCase() === 'firing').length
  const resolved = alerts.value.filter((a) => a.status?.toLowerCase() === 'resolved').length
  const critical = alerts.value.filter((a) => a.severity?.toLowerCase() === 'critical').length

  return [
    {
      key: 'all',
      label: '全部告警',
      value: total,
      icon: Bell,
      color: 'var(--text-primary)',
      bg: 'rgba(255,255,255,0.10)',
      kind: 'status',
    },
    {
      key: 'firing',
      label: '触发中',
      value: firing,
      icon: WarningFilled,
      color: 'var(--danger)',
      bg: 'rgba(255,69,58,0.12)',
      kind: 'status',
    },
    {
      key: 'resolved',
      label: '已恢复',
      value: resolved,
      icon: CircleCheckFilled,
      color: 'var(--success)',
      bg: 'rgba(48,209,88,0.12)',
      kind: 'status',
    },
    {
      key: 'critical',
      label: '严重告警',
      value: critical,
      icon: CloseBold,
      color: 'var(--danger)',
      bg: 'rgba(255,69,58,0.15)',
      kind: 'severity',
    },
  ]
})

const isStatActive = (stat: StatItem) => {
  if (stat.kind === 'status') return statusFilter.value === stat.key
  return severityFilter.value === stat.key
}

const onStatClick = (stat: StatItem) => {
  if (stat.kind === 'status') {
    statusFilter.value = stat.key as 'all' | 'firing' | 'resolved'
  } else {
    severityFilter.value = severityFilter.value === stat.key ? '' : stat.key
  }
}

// 过滤与排序
const filteredAlerts = computed(() => {
  let result = [...alerts.value]

  // 状态筛选
  if (statusFilter.value !== 'all') {
    result = result.filter((a) => a.status?.toLowerCase() === statusFilter.value)
  }

  // 级别筛选
  if (severityFilter.value) {
    result = result.filter((a) => a.severity?.toLowerCase() === severityFilter.value.toLowerCase())
  }

  // 搜索
  const q = searchQuery.value.trim().toLowerCase()
  if (q) {
    result = result.filter(
      (a) =>
        a.alertName?.toLowerCase().includes(q) ||
        a.summary?.toLowerCase().includes(q) ||
        a.description?.toLowerCase().includes(q)
    )
  }

  // 排序
  result.sort((a, b) => {
    if (sortBy.value === 'severity') {
      return severityMeta(b.severity).weight - severityMeta(a.severity).weight
    }
    const field = sortBy.value
    const ta = new Date(a[field] || 0).getTime()
    const tb = new Date(b[field] || 0).getTime()
    return tb - ta
  })

  return result
})

const loadAlerts = async () => {
  loading.value = true
  try {
    alerts.value = await alertApi.getRecent(100)
    lastUpdated.value = new Date().toLocaleTimeString()
  } finally {
    loading.value = false
  }
}

const ack = async (alert: AlertEvent) => {
  try {
    await ElMessageBox.confirm(`确认已处理该告警？\n${alert.alertName}`, '告警确认', {
      confirmButtonText: '确认',
      cancelButtonText: '取消',
      type: 'warning',
    })
    await alertApi.acknowledge(alert.fingerprint)
    ElMessage.success('告警已确认')
    loadAlerts()
  } catch (e: any) {
    if (e !== 'cancel') {
      // 错误已由 request 拦截器提示
    }
  }
}

const isExpanded = (fingerprint: string) => expandedSet.value.has(fingerprint)

const toggleExpand = (fingerprint: string) => {
  if (expandedSet.value.has(fingerprint)) {
    expandedSet.value.delete(fingerprint)
  } else {
    expandedSet.value.add(fingerprint)
  }
}

const openExternal = (url?: string) => {
  if (!url) return
  window.open(url, '_blank', 'noopener,noreferrer')
}

const formatTime = (value?: string) => {
  if (!value) return '—'
  const date = new Date(value)
  return isNaN(date.getTime()) ? value : date.toLocaleString()
}

const relativeTime = (value?: string) => {
  if (!value) return '—'
  const date = new Date(value)
  if (isNaN(date.getTime())) return value

  const diff = Date.now() - date.getTime()
  const seconds = Math.floor(diff / 1000)
  const minutes = Math.floor(seconds / 60)
  const hours = Math.floor(minutes / 60)
  const days = Math.floor(hours / 24)

  if (seconds < 10) return '刚刚'
  if (seconds < 60) return `${seconds} 秒前`
  if (minutes < 60) return `${minutes} 分钟前`
  if (hours < 24) return `${hours} 小时前`
  if (days < 30) return `${days} 天前`
  return formatTime(value)
}

onMounted(loadAlerts)
</script>

<style scoped>
.alerts-view {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

/* 页头 */
.alerts-header {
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

.header-actions {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}

.last-updated {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--text-tertiary);
}

/* 统计卡片 */
.stats-strip {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--space-md);
}

.stat-card {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-md);
  background: var(--glass-bg);
  backdrop-filter: blur(20px) saturate(140%);
  -webkit-backdrop-filter: blur(20px) saturate(140%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-md);
  cursor: pointer;
  transition: var(--transition-smooth);
}

.stat-card:hover {
  background: var(--glass-bg-hover);
  transform: translateY(-2px);
}

.stat-card.active {
  border-color: var(--glass-border-bright);
  background: var(--glass-bg-active);
}

.stat-icon {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 40px;
  height: 40px;
  border-radius: var(--radius-sm);
}

.stat-value {
  font-size: 22px;
  font-weight: var(--weight-bold);
  color: var(--text-primary);
  line-height: 1.2;
}

.stat-label {
  font-size: 12px;
  color: var(--text-tertiary);
  margin-top: 2px;
}

/* 工具栏 */
.toolbar {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  flex-wrap: wrap;
}

.search-input {
  flex: 1;
  min-width: 240px;
}

.filter-select {
  width: 140px;
}

.sort-select {
  width: 130px;
}

/* 告警卡片列表 */
.alert-list {
  flex: 1;
  min-height: 200px;
}

.alert-list > div {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.alert-card {
  position: relative;
  display: flex;
  overflow: hidden;
  transition: var(--transition-smooth);
}

.alert-card:hover {
  background: var(--glass-bg-hover);
  box-shadow: var(--shadow-md);
  transform: translateY(-2px);
}

.severity-bar {
  width: 4px;
  flex-shrink: 0;
  background: var(--severity-color, var(--text-tertiary));
  transition: width 0.2s ease;
}

.alert-card:hover .severity-bar {
  width: 6px;
}

.alert-main {
  flex: 1;
  padding: var(--space-md);
  min-width: 0;
}

/* 卡片头部 */
.alert-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-sm);
  margin-bottom: 10px;
}

.alert-title-row {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.severity-icon {
  flex-shrink: 0;
  margin-top: 1px;
}

.alert-name {
  font-size: var(--text-callout);
  font-weight: var(--weight-semibold);
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.alert-tags {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-shrink: 0;
}

.status-tag {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

/* 摘要 */
.alert-summary {
  font-size: var(--text-body);
  color: var(--text-secondary);
  line-height: 1.5;
  margin-bottom: 10px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 时间概览 */
.alert-meta {
  display: flex;
  align-items: center;
  gap: var(--space-md);
  margin-bottom: 12px;
}

.meta-item {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  color: var(--text-tertiary);
}

/* 详情区域 */
.alert-detail {
  animation: fade-in 0.25s ease;
}

.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: var(--space-md);
}

.detail-block {
  min-width: 0;
}

.detail-block.full {
  grid-column: 1 / -1;
}

.detail-label {
  font-size: 11px;
  font-weight: var(--weight-semibold);
  color: var(--text-tertiary);
  text-transform: uppercase;
  letter-spacing: 0.5px;
  margin-bottom: 6px;
}

.detail-text {
  font-size: var(--text-caption);
  color: var(--text-secondary);
  line-height: 1.6;
  word-break: break-word;
}

.detail-code {
  display: inline-block;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-secondary);
  background: rgba(255, 255, 255, 0.05);
  border: 1px solid var(--glass-border);
  border-radius: 6px;
  padding: 4px 8px;
  word-break: break-all;
  max-width: 100%;
}

.label-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.label-tag {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.timeline-row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-md);
  font-size: var(--text-caption);
  color: var(--text-secondary);
}

.timeline-row strong {
  color: var(--text-tertiary);
  font-weight: var(--weight-medium);
}

/* 操作栏 */
.alert-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-top: 12px;
}

.footer-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.detail-toggle {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 8px;
  background: transparent;
  border: none;
  color: var(--text-tertiary);
  font-size: 13px;
  font-weight: var(--weight-medium);
  cursor: pointer;
  border-radius: var(--radius-sm);
  transition: var(--transition-fast);
}

.detail-toggle:hover {
  color: var(--brand-blue);
  background: rgba(10, 132, 255, 0.08);
}

/* 空状态 */
.empty-state {
  margin-top: var(--space-xl);
}

.empty-illustration {
  display: flex;
  align-items: center;
  justify-content: center;
  width: 80px;
  height: 80px;
  border-radius: 50%;
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  margin: 0 auto var(--space-md);
}

.empty-hint {
  text-align: center;
  color: var(--text-tertiary);
  font-size: var(--text-caption);
}

/* 动画 */
@keyframes fade-in {
  from {
    opacity: 0;
    transform: translateY(-6px);
  }
  to {
    opacity: 1;
    transform: translateY(0);
  }
}

.alert-card-enter-active,
.alert-card-leave-active {
  transition: all 0.35s var(--ease-spring);
}

.alert-card-enter-from,
.alert-card-leave-to {
  opacity: 0;
  transform: translateY(16px) scale(0.98);
}

/* 响应式 */
@media (max-width: 1024px) {
  .stats-strip {
    grid-template-columns: repeat(2, 1fr);
  }
  .detail-grid {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 640px) {
  .alerts-header {
    flex-direction: column;
    align-items: flex-start;
  }
  .stats-strip {
    grid-template-columns: 1fr;
  }
  .alert-header {
    flex-direction: column;
  }
  .alert-meta {
    flex-direction: column;
    align-items: flex-start;
    gap: 4px;
  }
  .alert-footer {
    flex-direction: column;
    align-items: flex-start;
    gap: 8px;
  }
}
</style>
