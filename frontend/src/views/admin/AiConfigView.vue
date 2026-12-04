<template>
  <div class="ai-config-page">
    <!-- ===== 顶部标题栏 ===== -->
    <div class="page-header">
      <div class="header-left">
        <div class="title-row">
          <h2 class="page-title">AI 配置中心</h2>
          <el-tag v-if="modifiedCount > 0" type="warning" effect="dark" class="changed-badge">
            {{ modifiedCount }} 项待保存
          </el-tag>
        </div>
        <p class="page-desc">动态调整 RAG 召回、模型参数、缓存策略与安全阈值，配置即时生效无需重启</p>
      </div>
      <div class="header-actions">
        <el-button v-if="modifiedCount > 0" type="primary" :loading="savingAll" @click="handleSaveAll">
          保存全部更改
        </el-button>
        <el-button type="danger" plain :loading="resetting" @click="handleResetAll"> 恢复全部默认 </el-button>
      </div>
    </div>

    <!-- ===== 配置卡片网格 ===== -->
    <div v-loading="loading" class="config-grid">
      <div
        v-for="groupMeta in displayGroups"
        :key="groupMeta.key"
        class="config-card glass-config-card"
        :style="{ '--accent': groupMeta.color }"
      >
        <!-- 卡片头部 -->
        <div class="card-head">
          <div class="card-head-left">
            <span class="card-icon" :style="{ background: groupMeta.glassBg, borderColor: groupMeta.color }">
              <el-icon :size="18" :color="groupMeta.color"><component :is="groupMeta.icon" /></el-icon>
            </span>
            <div>
              <div class="card-title">{{ groupMeta.label }}</div>
              <div class="card-subtitle">{{ groupMeta.desc }}</div>
            </div>
          </div>
          <el-button text size="small" class="reset-link" @click="handleResetGroup(groupMeta.key)">
            重置默认
          </el-button>
        </div>

        <!-- 配置项列表 — 纵向布局 -->
        <div class="config-rows">
          <div
            v-for="cfg in grouped[groupMeta.key] || []"
            :key="cfg.configKey"
            class="config-row"
            :class="{ modified: isModified(cfg) }"
          >
            <!-- 第1行：标签 + 默认值提示 -->
            <div class="row-header">
              <div class="row-label">
                <span class="label-text">{{ cfg.label }}</span>
                <el-tooltip v-if="cfg.description" :content="cfg.description" placement="top" :show-after="300">
                  <el-icon class="info-icon"><QuestionFilled /></el-icon>
                </el-tooltip>
                <span v-if="isModified(cfg)" class="modified-dot" :style="{ background: groupMeta.color }"></span>
              </div>
              <div class="row-default">
                <span class="default-tag">默认: {{ cfg.defaultValue }}</span>
              </div>
            </div>

            <!-- 第2行：控件（全宽） -->
            <div class="row-control">
              <!-- LLM 模型选择 -->
              <template v-if="cfg.configKey === 'llm.model'">
                <el-select v-model="form[cfg.configKey]" class="glass-select full-width">
                  <el-option v-for="m in models" :key="m" :label="m" :value="m">
                    <span>{{ m }}</span>
                    <el-tag v-if="m === 'qwen-plus'" size="small" type="success" style="margin-left: 8px">推荐</el-tag>
                  </el-option>
                </el-select>
              </template>

              <!-- 嵌入模型选择 -->
              <template v-else-if="cfg.configKey === 'llm.embedding_model'">
                <el-select v-model="form[cfg.configKey]" class="glass-select full-width">
                  <el-option v-for="m in embeddingModels" :key="m" :label="m" :value="m" />
                </el-select>
              </template>

              <!-- 布尔开关 -->
              <template v-else-if="isSwitchConfig(cfg)">
                <el-switch
                  v-model="form[cfg.configKey]"
                  active-value="true"
                  inactive-value="false"
                  class="glass-switch"
                  style="--el-switch-on-color: var(--brand-green); --el-switch-off-color: var(--danger)"
                />
              </template>

              <!-- API Key 密码输入 -->
              <template v-else-if="isPasswordConfig(cfg)">
                <el-input
                  v-model="form[cfg.configKey]"
                  type="password"
                  show-password
                  placeholder="未配置"
                  class="glass-input full-width"
                />
              </template>

              <!-- 通用字符串配置 -->
              <template v-else-if="cfg.valueType === 'string'">
                <el-input
                  v-model="form[cfg.configKey]"
                  :type="isLongTextConfig(cfg) ? 'textarea' : 'text'"
                  :rows="isLongTextConfig(cfg) ? 2 : undefined"
                  resize="none"
                  class="glass-input full-width"
                />
              </template>

              <!-- 浮点数（滑块 + 数字） -->
              <template v-else-if="cfg.valueType === 'float'">
                <div class="float-control">
                  <el-slider
                    v-model="formNum[cfg.configKey]"
                    :min="cfg.minValue ? Number(cfg.minValue) : 0"
                    :max="cfg.maxValue ? Number(cfg.maxValue) : 1"
                    :step="0.05"
                    :show-tooltip="false"
                    class="param-slider glass-slider"
                  />
                  <el-input-number
                    v-model="formNum[cfg.configKey]"
                    :min="cfg.minValue ? Number(cfg.minValue) : undefined"
                    :max="cfg.maxValue ? Number(cfg.maxValue) : undefined"
                    :step="0.05"
                    :precision="2"
                    controls-position="right"
                    size="small"
                    style="width: 90px"
                    class="glass-input-number"
                  />
                </div>
              </template>

              <!-- 整数 -->
              <template v-else>
                <el-input-number
                  v-model="formNum[cfg.configKey]"
                  :min="cfg.minValue ? Number(cfg.minValue) : undefined"
                  :max="cfg.maxValue ? Number(cfg.maxValue) : undefined"
                  :step="1"
                  controls-position="right"
                  style="width: 130px"
                  class="glass-input-number"
                />
              </template>
            </div>
          </div>
        </div>

        <!-- 卡片底部操作 -->
        <div class="card-foot">
          <el-button
            type="primary"
            size="small"
            :loading="saving[groupMeta.key]"
            :style="{ background: groupMeta.color, borderColor: groupMeta.color }"
            @click="handleSaveGroup(groupMeta.key)"
          >
            保存本组
          </el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { QuestionFilled, Search, Cpu, Link, Promotion, Opportunity, Lightning } from '@element-plus/icons-vue'
import { aiConfigApi, type AiConfig } from '@/api/aiConfig'

// ===================== 分组元数据 =====================
const groupOrder = [
  {
    key: 'connection',
    label: '基础连接',
    desc: 'API Key 与服务地址配置',
    icon: 'Link',
    color: 'var(--brand-teal)',
    glassBg: 'rgba(48, 209, 88, 0.12)',
  },
  {
    key: 'web_search',
    label: '联网搜索',
    desc: 'Tavily 联网搜索开关与配置',
    icon: 'Opportunity',
    color: 'var(--brand-purple)',
    glassBg: 'rgba(191, 90, 242, 0.12)',
  },
  {
    key: 'llm',
    label: 'LLM 模型参数',
    desc: '模型选择与生成温度',
    icon: 'Cpu',
    color: 'var(--brand-indigo)',
    glassBg: 'rgba(94, 92, 230, 0.12)',
  },
  {
    key: 'rag',
    label: 'RAG 检索参数',
    desc: '控制召回数量与融合策略',
    icon: 'Search',
    color: 'var(--brand-blue)',
    glassBg: 'rgba(10, 132, 255, 0.12)',
  },
  {
    key: 'cache',
    label: '缓存策略',
    desc: '高频问题缓存触发与过期',
    icon: 'Lightning',
    color: 'var(--brand-green)',
    glassBg: 'rgba(48, 209, 88, 0.12)',
  },
  {
    key: 'safety',
    label: '安全阈值',
    desc: '置信度兜底触发条件',
    icon: 'Promotion',
    color: 'var(--brand-orange)',
    glassBg: 'rgba(255, 159, 10, 0.12)',
  },
]

const groupMetaMap = Object.fromEntries(groupOrder.map((group) => [group.key, group]))

// ===================== 数据 =====================
const loading = ref(true)
const grouped = ref<Record<string, AiConfig[]>>({})
const models = ref<string[]>([])
const embeddingModels = ref<string[]>([])
const resetting = ref(false)
const savingAll = ref(false)
const saving = reactive<Record<string, boolean>>({})

const form = reactive<Record<string, string>>({})
const formNum = reactive<Record<string, number>>({})

const displayGroups = computed(() => {
  const keys = Object.keys(grouped.value)
  const orderedKeys = [
    ...groupOrder.map((group) => group.key).filter((key) => keys.includes(key)),
    ...keys.filter((key) => !groupMetaMap[key]),
  ]

  return orderedKeys.map((key) => {
    const fallback = grouped.value[key]?.[0]
    return (
      groupMetaMap[key] || {
        key,
        label: fallback?.groupName || key,
        desc: '接口返回的系统配置分组',
        icon: 'Cpu',
        color: 'var(--text-tertiary)',
        glassBg: 'var(--glass-bg)',
      }
    )
  })
})

// 未保存修改数
const modifiedCount = computed(() => {
  let count = 0
  for (const items of Object.values(grouped.value)) {
    for (const cfg of items) {
      if (isModified(cfg)) count++
    }
  }
  return count
})

// ===================== 初始化 =====================
onMounted(async () => {
  await Promise.all([loadConfigs(), loadModels(), loadEmbeddingModels()])
  loading.value = false
})

const loadConfigs = async () => {
  grouped.value = await aiConfigApi.listAll()
  for (const key of Object.keys(form)) delete form[key]
  for (const key of Object.keys(formNum)) delete formNum[key]
  for (const items of Object.values(grouped.value)) {
    for (const cfg of items) {
      if (cfg.valueType === 'string') {
        form[cfg.configKey] = cfg.configValue
      } else {
        formNum[cfg.configKey] = Number(cfg.configValue)
      }
    }
  }
}

const loadModels = async () => {
  models.value = await aiConfigApi.getModels()
}

const loadEmbeddingModels = async () => {
  embeddingModels.value = await aiConfigApi.getEmbeddingModels()
}

// ===================== 工具方法 =====================
const isModified = (cfg: AiConfig) => {
  const current = cfg.valueType === 'string' ? form[cfg.configKey] : String(formNum[cfg.configKey])
  return current !== cfg.configValue
}

const isLongTextConfig = (cfg: AiConfig) =>
  cfg.configKey.includes('msg') ||
  cfg.label.includes('话术') ||
  cfg.configValue.length > 24 ||
  cfg.defaultValue.length > 24

const isPasswordConfig = (cfg: AiConfig) => cfg.configKey.includes('api_key') || cfg.configKey.includes('apikey')

const isSwitchConfig = (cfg: AiConfig) =>
  cfg.configKey === 'web_search.enabled' || cfg.configKey === 'cache.enable' || cfg.configKey === 'safety.enable_guard'

const collectGroup = (groupKey: string) => {
  const items = grouped.value[groupKey] || []
  const params: Record<string, string> = {}
  for (const cfg of items) {
    params[cfg.configKey] =
      cfg.valueType === 'string' ? (form[cfg.configKey] ?? '') : String(formNum[cfg.configKey] ?? 0)
  }
  return params
}

const collectAll = () => {
  const params: Record<string, string> = {}
  for (const items of Object.values(grouped.value)) {
    for (const cfg of items) {
      params[cfg.configKey] =
        cfg.valueType === 'string' ? (form[cfg.configKey] ?? '') : String(formNum[cfg.configKey] ?? 0)
    }
  }
  return params
}

// ===================== 操作 =====================
const handleSaveGroup = async (groupKey: string) => {
  saving[groupKey] = true
  try {
    await aiConfigApi.batchUpdate(collectGroup(groupKey))
    await loadConfigs()
    ElMessage.success('已保存，配置立即生效')
  } finally {
    saving[groupKey] = false
  }
}

const handleSaveAll = async () => {
  savingAll.value = true
  try {
    await aiConfigApi.batchUpdate(collectAll())
    await loadConfigs()
    ElMessage.success('全部配置已保存，立即生效')
  } finally {
    savingAll.value = false
  }
}

const handleResetGroup = async (groupKey: string) => {
  const meta = groupOrder.find((g) => g.key === groupKey)!
  await ElMessageBox.confirm(`确认将「${meta.label}」恢复为默认值？`, '提示', { type: 'warning' })
  await aiConfigApi.resetGroup(groupKey)
  await loadConfigs()
  ElMessage.success('已恢复默认值')
}

const handleResetAll = async () => {
  await ElMessageBox.confirm('确认将全部配置恢复为出厂默认值？', '警告', {
    type: 'warning',
    confirmButtonText: '确认重置',
    confirmButtonClass: 'el-button--danger',
  })
  resetting.value = true
  try {
    await aiConfigApi.resetAll()
    await loadConfigs()
    ElMessage.success('全部配置已恢复默认值')
  } finally {
    resetting.value = false
  }
}
</script>

<style scoped>
/* ===== 整体布局 ===== */
.ai-config-page {
  height: 100%;
  overflow-y: auto;
  padding: var(--space-lg);
  background: var(--bg-deep);
}

/* ===== 顶部标题栏 ===== */
.page-header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  margin-bottom: var(--space-lg);
  gap: var(--space-md);
}

.title-row {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
  margin-bottom: 4px;
}

.page-title {
  font-size: var(--text-headline);
  font-weight: 700;
  color: var(--text-primary);
  margin: 0;
  letter-spacing: -0.02em;
  text-shadow: 0 2px 8px rgba(0, 0, 0, 0.3);
}

.changed-badge {
  font-size: 12px;
  border-radius: var(--radius-pill);
  font-weight: 500;
  backdrop-filter: blur(8px) saturate(140%);
  background: rgba(255, 159, 10, 0.15) !important;
  border: 1px solid rgba(255, 159, 10, 0.3) !important;
  color: var(--brand-orange) !important;
}

.page-desc {
  font-size: 14px;
  color: var(--text-tertiary);
  margin: 0;
  line-height: 1.5;
}

.header-actions {
  display: flex;
  gap: var(--space-sm);
  flex-shrink: 0;
  align-items: center;
}

/* ===== 卡片网格 ===== */
.config-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: var(--space-md);
}

/* ===== 玻璃配置卡片 ===== */
.glass-config-card {
  background: var(--glass-bg);
  backdrop-filter: blur(30px) saturate(160%);
  -webkit-backdrop-filter: blur(30px) saturate(160%);
  border-radius: var(--radius-lg);
  border: 1px solid var(--glass-border);
  display: flex;
  flex-direction: column;
  overflow: hidden;
  transition: all 0.4s var(--ease-spring);
  position: relative;
  box-shadow: var(--shadow-sm);
}

/* 玻璃折射顶部效果 */
.glass-config-card::before {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 3px;
  background: var(--accent);
  border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  box-shadow:
    0 0 20px var(--accent),
    0 4px 12px var(--accent);
  opacity: 0.6;
  z-index: 2;
}

/* 玻璃高光 */
.glass-config-card::after {
  content: '';
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  height: 50%;
  border-radius: var(--radius-lg) var(--radius-lg) 0 0;
  background: linear-gradient(180deg, rgba(255, 255, 255, 0.06) 0%, transparent 100%);
  pointer-events: none;
  z-index: 1;
}

.glass-config-card:hover {
  transform: translateY(-4px);
  box-shadow:
    var(--shadow-md),
    0 0 40px var(--accent);
  border-color: var(--glass-border-bright);
  background: var(--glass-bg-hover);
}

/* ===== 卡片头部 ===== */
.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-md) var(--space-md) var(--space-sm);
  border-bottom: 1px solid var(--glass-border);
  position: relative;
  z-index: 2;
}

.card-head-left {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}

.card-icon {
  width: 40px;
  height: 40px;
  border-radius: var(--radius-md);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  backdrop-filter: blur(16px) saturate(140%);
  border: 1.5px solid;
  box-shadow: 0 4px 16px rgba(0, 0, 0, 0.2);
  transition: all 0.3s ease;
}

.glass-config-card:hover .card-icon {
  transform: scale(1.08) rotate(-2deg);
  box-shadow: 0 6px 24px var(--accent);
}

.card-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  line-height: 1.4;
  letter-spacing: -0.01em;
}

.card-subtitle {
  font-size: 12px;
  color: var(--text-tertiary);
  margin-top: 2px;
  line-height: 1.4;
}

.reset-link {
  color: var(--text-tertiary) !important;
  font-size: 12px;
  transition: all 0.2s ease;
  border-radius: var(--radius-sm);
  padding: 4px 10px;
}

.reset-link:hover {
  color: var(--text-secondary) !important;
  background: var(--glass-bg-hover) !important;
  transform: translateY(-1px);
}

/* ===== 配置行 — 纵向布局 ===== */
.config-rows {
  flex: 1;
  padding: var(--space-xs) 0;
  position: relative;
  z-index: 2;
}

.config-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 8px var(--space-md);
  border-radius: 0;
  transition: all 0.25s ease;
  position: relative;
  border-bottom: 1px solid var(--glass-border);
}

.config-row:last-child {
  border-bottom: none;
}

.config-row:hover {
  background: var(--glass-bg-hover);
  backdrop-filter: blur(12px) saturate(140%);
}

.config-row.modified {
  background: rgba(255, 159, 10, 0.06);
  border-left: 2px solid var(--brand-orange);
}

.config-row.modified:hover {
  background: rgba(255, 159, 10, 0.1);
}

/* ===== 行头部：标签 + 默认值 ===== */
.row-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-sm);
}

.row-label {
  display: flex;
  align-items: center;
  gap: 5px;
  flex-shrink: 0;
  min-width: 0;
}

.label-text {
  font-size: 13px;
  color: var(--text-secondary);
  font-weight: 500;
  line-height: 1.4;
}

.info-icon {
  font-size: 13px;
  color: var(--text-quaternary);
  cursor: default;
  flex-shrink: 0;
  transition: color 0.2s ease;
}

.info-icon:hover {
  color: var(--text-tertiary);
}

/* 修改指示点 */
.modified-dot {
  display: inline-block;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  flex-shrink: 0;
  box-shadow: 0 0 8px var(--accent);
  animation: pulse-dot 2s ease-in-out infinite;
}

@keyframes pulse-dot {
  0%,
  100% {
    opacity: 1;
    transform: scale(1);
  }
  50% {
    opacity: 0.6;
    transform: scale(0.85);
  }
}

/* 默认值标签 */
.row-default {
  display: flex;
  align-items: center;
  flex-shrink: 0;
}

.default-tag {
  font-size: 11px;
  color: var(--text-quaternary);
  font-family: var(--font-mono);
  background: var(--bg-elevated);
  border: 1px solid var(--glass-border);
  padding: 1px 6px;
  border-radius: 4px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 140px;
  line-height: 1.45;
}

/* ===== 控件区（全宽） ===== */
.row-control {
  width: 100%;
}

.full-width {
  width: 100% !important;
}

.float-control {
  display: flex;
  align-items: center;
  gap: var(--space-sm);
}

/* ===== 玻璃输入框 — 强制单行高度 ===== */
.glass-input :deep(.el-input__wrapper) {
  background: var(--glass-bg) !important;
  backdrop-filter: blur(20px) saturate(140%) !important;
  box-shadow: 0 0 0 1px var(--glass-border) !important;
  border-radius: var(--radius-md) !important;
  padding: 4px 12px !important;
  transition: all 0.3s ease !important;
}

.glass-input :deep(.el-input__wrapper.is-focus) {
  box-shadow:
    0 0 0 2px rgba(0, 122, 255, 0.2),
    0 0 0 1px var(--brand-blue) !important;
  background: var(--glass-bg-active) !important;
}

.glass-input :deep(.el-input__inner) {
  color: var(--text-primary) !important;
  font-size: 13px;
  white-space: nowrap !important;
  overflow: hidden !important;
  text-overflow: ellipsis !important;
}

.glass-input :deep(.el-textarea__inner) {
  background: var(--glass-bg) !important;
  border: 1px solid var(--glass-border) !important;
  border-radius: var(--radius-md) !important;
  color: var(--text-primary) !important;
  font-size: 13px;
  transition: all 0.3s ease !important;
  min-height: 60px !important;
}

.glass-input :deep(.el-textarea__inner:focus) {
  border-color: var(--brand-blue) !important;
  box-shadow: 0 0 0 3px rgba(0, 122, 255, 0.15) !important;
  background: var(--glass-bg-active) !important;
}

/* ===== 玻璃滑块 ===== */
.glass-slider :deep(.el-slider__runway) {
  height: 4px;
  background: var(--glass-bg) !important;
  border-radius: 2px;
  box-shadow: inset 0 1px 2px rgba(0, 0, 0, 0.2);
}

.glass-slider :deep(.el-slider__bar) {
  background: var(--accent) !important;
  height: 4px;
  border-radius: 2px;
  box-shadow: 0 0 12px var(--accent);
}

.glass-slider :deep(.el-slider__button) {
  width: 14px;
  height: 14px;
  border: 2px solid var(--accent) !important;
  background: var(--bg-elevated) !important;
  box-shadow:
    0 0 12px var(--accent),
    0 2px 8px rgba(0, 0, 0, 0.3);
  transition: all 0.2s ease;
}

.glass-slider :deep(.el-slider__button:hover) {
  transform: scale(1.3);
  box-shadow:
    0 0 20px var(--accent),
    0 2px 8px rgba(0, 0, 0, 0.3);
}

.glass-slider :deep(.el-slider__button.dragging) {
  transform: scale(1.2);
}

/* ===== 玻璃数字输入 ===== */
.glass-input-number :deep(.el-input__wrapper) {
  background: var(--glass-bg) !important;
  backdrop-filter: blur(20px) saturate(140%) !important;
  box-shadow: 0 0 0 1px var(--glass-border) !important;
  border-radius: var(--radius-md) !important;
  transition: all 0.3s ease !important;
}

.glass-input-number :deep(.el-input__wrapper.is-focus) {
  box-shadow:
    0 0 0 2px rgba(0, 122, 255, 0.2),
    0 0 0 1px var(--brand-blue) !important;
  background: var(--glass-bg-active) !important;
}

.glass-input-number :deep(.el-input__inner) {
  color: var(--text-primary) !important;
  font-size: 13px;
  font-family: var(--font-mono);
}

.glass-input-number :deep(.el-input-number__decrease),
.glass-input-number :deep(.el-input-number__increase) {
  background: var(--glass-bg) !important;
  border-left: 1px solid var(--glass-border) !important;
  color: var(--text-tertiary) !important;
  transition: all 0.2s ease;
}

.glass-input-number :deep(.el-input-number__decrease:hover),
.glass-input-number :deep(.el-input-number__increase:hover) {
  color: var(--text-primary) !important;
  background: var(--glass-bg-hover) !important;
}

/* ===== 卡片底部 ===== */
.card-foot {
  padding: var(--space-sm) var(--space-md);
  border-top: 1px solid var(--glass-border);
  background: var(--glass-bg);
  backdrop-filter: blur(16px) saturate(140%);
  position: relative;
  z-index: 2;
}

:deep(.el-button--danger) {
  background: rgba(255, 69, 58, 0.15) !important;
  border: 1px solid rgba(255, 69, 58, 0.3) !important;
  color: var(--danger) !important;
  border-radius: var(--radius-pill) !important;
  transition: all 0.3s ease !important;
}

:deep(.el-button--danger:hover) {
  background: rgba(255, 69, 58, 0.25) !important;
  border-color: rgba(255, 69, 58, 0.5) !important;
  transform: translateY(-2px) !important;
  box-shadow: 0 4px 16px rgba(255, 69, 58, 0.25) !important;
}
</style>
