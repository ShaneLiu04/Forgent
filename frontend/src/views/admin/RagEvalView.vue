<template>
  <div class="rag-eval-view page-container">
    <!-- 页头 -->
    <div class="page-header">
      <div>
        <h2 class="page-h2">RAG <span class="gradient-text">评测</span></h2>
        <p class="page-desc">构建评测数据集、执行 RAG 流水线评测并查看召回与生成指标</p>
      </div>
    </div>

    <el-tabs v-model="activeTab" class="glass-tabs" type="border-card">
      <!-- ===== Datasets ===== -->
      <el-tab-pane label="Datasets" name="datasets">
        <div class="tab-toolbar">
          <el-button type="primary" :icon="Plus" @click="openCreateDialog"> 新建数据集 </el-button>
        </div>

        <el-table v-loading="loading" :data="datasets" class="glass-table" @row-click="onDatasetRowClick">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="name" label="名称" min-width="160" />
          <el-table-column prop="description" label="描述" min-width="200" show-overflow-tooltip />
          <el-table-column prop="status" label="状态" width="110">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createTime" label="创建时间" width="170" />
        </el-table>
      </el-tab-pane>

      <!-- ===== Runs ===== -->
      <el-tab-pane label="Runs" name="runs">
        <div class="tab-toolbar">
          <el-button :icon="RefreshRight" circle size="small" :loading="runLoading" @click="loadRuns" />
        </div>

        <el-table v-loading="runLoading" :data="runs" class="glass-table">
          <el-table-column prop="runId" label="Run ID" min-width="200" show-overflow-tooltip />
          <el-table-column prop="datasetId" label="数据集 ID" width="110" />
          <el-table-column prop="status" label="状态" width="120">
            <template #default="{ row }">
              <el-tag :type="statusType(row.status)" size="small">{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="进度" width="140">
            <template #default="{ row }">{{ row.completedQuestions }} / {{ row.totalQuestions }}</template>
          </el-table-column>
          <el-table-column prop="createTime" label="创建时间" width="170" />
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" :icon="View" @click.stop="openResults(row)"> 结果 </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- ===== Results ===== -->
      <el-tab-pane label="Results" name="results">
        <template v-if="selectedRun">
          <div class="results-header">
            <div class="run-title">
              Run: <span class="mono">{{ selectedRun.runId }}</span>
              <el-tag :type="statusType(selectedRun.status)" size="small" style="margin-left: 10px">
                {{ selectedRun.status }}
              </el-tag>
            </div>
            <div class="result-actions">
              <el-button type="primary" :icon="Download" size="small" @click="exportRun('csv')"> 导出 CSV </el-button>
              <el-button :icon="Download" size="small" @click="exportRun('json')"> 导出 JSON </el-button>
            </div>
          </div>

          <div class="metrics-strip">
            <div v-for="m in metricCards" :key="m.key" class="metric-card glass-surface">
              <div class="metric-label">{{ m.label }}</div>
              <div class="metric-value">{{ m.value }}</div>
            </div>
          </div>

          <el-table v-loading="resultLoading" :data="results" class="glass-table" height="calc(100% - 200px)">
            <el-table-column prop="questionId" label="Question ID" width="110" />
            <el-table-column prop="query" label="问题" min-width="180" show-overflow-tooltip />
            <el-table-column prop="generatedAnswer" label="生成答案" min-width="240" show-overflow-tooltip />
            <el-table-column label="召回 Chunk 数" width="120">
              <template #default="{ row }">
                {{ (row.retrievedChunkIds || []).length }}
              </template>
            </el-table-column>
          </el-table>
        </template>

        <el-empty v-else description="请先选择一个 Run 查看结果" class="empty-state" />
      </el-tab-pane>
    </el-tabs>

    <!-- 新建数据集 -->
    <el-dialog v-model="createVisible" title="新建数据集" width="520px" class="glass-dialog">
      <el-form :model="createForm" label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="createForm.name" placeholder="数据集名称" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="createForm.description" type="textarea" :rows="3" placeholder="数据集描述" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">创建</el-button>
      </template>
    </el-dialog>

    <!-- 数据集详情 -->
    <ElDrawer v-model="detailVisible" title="数据集详情" size="620px" class="glass-drawer">
      <div v-if="selectedDataset" class="detail-body">
        <div class="detail-head">
          <h3 class="detail-title">{{ selectedDataset.name }}</h3>
          <p class="detail-desc">{{ selectedDataset.description || '暂无描述' }}</p>
        </div>

        <div class="detail-actions">
          <el-button type="primary" :icon="TrendCharts" :loading="starting" @click="startRun"> 开始评测 </el-button>
        </div>

        <h4 class="section-title">问题列表 ({{ questions.length }})</h4>
        <el-table :data="questions" class="glass-table" height="220">
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="query" label="问题" min-width="200" show-overflow-tooltip />
          <el-table-column prop="expectedAnswer" label="期望答案" min-width="160" show-overflow-tooltip />
        </el-table>

        <h4 class="section-title" style="margin-top: 18px">批量导入问题 (JSON)</h4>
        <el-input
          v-model="uploadJson"
          type="textarea"
          :rows="6"
          placeholder='[{ "query": "...", "expectedAnswer": "...", "expectedChunkIds": ["..."] }]'
        />
        <div class="upload-actions">
          <el-button type="primary" :loading="uploading" @click="handleAddQuestions"> 导入问题 </el-button>
        </div>
      </div>
    </ElDrawer>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, onUnmounted, computed } from 'vue'
import { ElMessage, ElDrawer } from 'element-plus'
import { Plus, RefreshRight, View, Download, TrendCharts } from '@element-plus/icons-vue'
import {
  ragEvalApi,
  type RagEvalDataset,
  type RagEvalQuestion,
  type RagEvalRun,
  type RagEvalResult,
} from '@/api/ragEval'

const activeTab = ref<'datasets' | 'runs' | 'results'>('datasets')
const loading = ref(false)
const runLoading = ref(false)
const resultLoading = ref(false)
const creating = ref(false)
const uploading = ref(false)
const starting = ref(false)

const datasets = ref<RagEvalDataset[]>([])
const runs = ref<RagEvalRun[]>([])
const results = ref<RagEvalResult[]>([])
const questions = ref<RagEvalQuestion[]>([])
const selectedDataset = ref<RagEvalDataset | null>(null)
const selectedRun = ref<RagEvalRun | null>(null)

const createVisible = ref(false)
const createForm = reactive({ name: '', description: '' })
const detailVisible = ref(false)
const uploadJson = ref('')

let pollTimer: ReturnType<typeof setInterval> | null = null

const statusType = (status?: string) => {
  const s = status?.toLowerCase() || ''
  if (s === 'running' || s === 'pending') return 'warning'
  if (s === 'completed' || s === 'success') return 'success'
  if (s === 'failed' || s === 'error') return 'danger'
  return 'info'
}

const metricCards = computed(() => {
  const m = selectedRun.value?.metrics || {}
  return [
    { key: 'recallAt5', label: 'Recall@5', value: formatMetric(m.recallAtK?.[2]) },
    { key: 'mrr', label: 'MRR', value: formatMetric(m.mrr) },
    { key: 'answerRelevance', label: 'Relevance', value: formatMetric(m.answerRelevance) },
    { key: 'faithfulness', label: 'Faithfulness', value: formatMetric(m.faithfulness) },
  ]
})

const formatMetric = (v: string | number | undefined | null) => {
  if (v === undefined || v === null || v === '') return '—'
  const n = Number(v)
  return Number.isNaN(n) ? String(v) : n.toFixed(3)
}

const loadDatasets = async () => {
  loading.value = true
  try {
    datasets.value = (await ragEvalApi.listDatasets()) || []
  } finally {
    loading.value = false
  }
}

const loadRuns = async () => {
  runLoading.value = true
  try {
    runs.value = (await ragEvalApi.listRuns()) || []
  } finally {
    runLoading.value = false
  }
}

const openCreateDialog = () => {
  createForm.name = ''
  createForm.description = ''
  createVisible.value = true
}

const submitCreate = async () => {
  if (!createForm.name.trim()) {
    ElMessage.warning('请输入数据集名称')
    return
  }
  creating.value = true
  try {
    await ragEvalApi.createDataset({ name: createForm.name, description: createForm.description })
    ElMessage.success('数据集创建成功')
    createVisible.value = false
    loadDatasets()
  } finally {
    creating.value = false
  }
}

const onDatasetRowClick = async (row: RagEvalDataset) => {
  selectedDataset.value = row
  detailVisible.value = true
  try {
    const res = await ragEvalApi.getDataset(row.id)
    questions.value = res?.questions || []
  } catch {
    questions.value = []
  }
}

const handleAddQuestions = async () => {
  if (!selectedDataset.value) return
  let list: Partial<RagEvalQuestion>[] = []
  try {
    list = JSON.parse(uploadJson.value)
    if (!Array.isArray(list)) throw new Error('JSON 应为数组')
  } catch (e: unknown) {
    ElMessage.error('JSON 解析失败：' + (e instanceof Error ? e.message : String(e)))
    return
  }
  uploading.value = true
  try {
    await ragEvalApi.addQuestions(selectedDataset.value.id, { questions: list })
    ElMessage.success(`已导入 ${list.length} 条问题`)
    uploadJson.value = ''
    const res = await ragEvalApi.getDataset(selectedDataset.value.id)
    questions.value = res?.questions || []
  } finally {
    uploading.value = false
  }
}

const startRun = async () => {
  if (!selectedDataset.value) return
  starting.value = true
  try {
    const runId = await ragEvalApi.startRun({ datasetId: selectedDataset.value.id })
    ElMessage.success('评测已启动：' + runId)
    activeTab.value = 'runs'
    loadRuns()
  } finally {
    starting.value = false
  }
}

const openResults = async (run: RagEvalRun) => {
  selectedRun.value = run
  activeTab.value = 'results'
  resultLoading.value = true
  try {
    const page = await ragEvalApi.getRunResults(run.runId)
    results.value = page?.records || []
  } finally {
    resultLoading.value = false
  }
}

const exportRun = (format: string) => {
  if (!selectedRun.value) return
  window.open(ragEvalApi.exportRun(selectedRun.value.runId, format), '_blank')
}

const startPolling = () => {
  stopPolling()
  pollTimer = setInterval(() => {
    if (runs.value.some((r) => r.status?.toLowerCase() === 'running')) {
      loadRuns()
    }
  }, 5000)
}

const stopPolling = () => {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

onMounted(() => {
  loadDatasets()
  loadRuns()
  startPolling()
})

onUnmounted(stopPolling)
</script>

<style scoped>
.rag-eval-view {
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

.tab-toolbar {
  display: flex;
  justify-content: flex-end;
  margin-bottom: var(--space-sm);
}

.glass-tabs :deep(.el-tabs__header) {
  background: var(--glass-bg);
  border-bottom: 1px solid var(--glass-border);
  border-radius: var(--radius-md) var(--radius-md) 0 0;
  padding: 0 8px;
  margin: 0;
}

.glass-tabs :deep(.el-tabs__item) {
  color: var(--text-tertiary);
}

.glass-tabs :deep(.el-tabs__item.is-active) {
  color: var(--brand-blue);
}

.glass-tabs :deep(.el-tabs__content) {
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  border-top: none;
  border-radius: 0 0 var(--radius-md) var(--radius-md);
  padding: var(--space-md);
}

.glass-table {
  background: transparent;
}

.results-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: var(--space-md);
}

.run-title {
  font-size: var(--text-callout);
  color: var(--text-secondary);
}

.result-actions {
  display: flex;
  gap: var(--space-sm);
}

.metrics-strip {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: var(--space-md);
  margin-bottom: var(--space-md);
}

.metric-card {
  padding: var(--space-md);
  border-radius: var(--radius-md);
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  backdrop-filter: blur(20px) saturate(140%);
}

.metric-label {
  font-size: 12px;
  color: var(--text-tertiary);
  text-transform: uppercase;
  letter-spacing: 0.5px;
  margin-bottom: 6px;
}

.metric-value {
  font-size: 22px;
  font-weight: var(--weight-bold);
  color: var(--text-primary);
}

.detail-body {
  display: flex;
  flex-direction: column;
  gap: var(--space-md);
}

.detail-head {
  border-bottom: 1px solid var(--glass-border);
  padding-bottom: var(--space-sm);
}

.detail-title {
  font-size: var(--text-callout);
  color: var(--text-primary);
  margin-bottom: 4px;
}

.detail-desc {
  font-size: var(--text-caption);
  color: var(--text-tertiary);
}

.section-title {
  font-size: 13px;
  color: var(--text-secondary);
  font-weight: var(--weight-semibold);
}

.upload-actions {
  display: flex;
  justify-content: flex-end;
}

.empty-state {
  margin-top: var(--space-xl);
}

.mono {
  font-family: var(--font-mono);
}

@media (max-width: 1024px) {
  .metrics-strip {
    grid-template-columns: repeat(2, 1fr);
  }
}

@media (max-width: 640px) {
  .metrics-strip {
    grid-template-columns: 1fr;
  }
  .results-header {
    flex-direction: column;
    align-items: flex-start;
    gap: var(--space-sm);
  }
}
</style>
