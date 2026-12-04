<template>
  <div class="experiment-view page-container">
    <!-- 页头 -->
    <div class="page-header">
      <div>
        <h2 class="page-h2">A/B <span class="gradient-text">实验</span></h2>
        <p class="page-desc">管理 Prompt、模型与 RAG 参数的 A/B 实验，查看各分组指标</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="openCreateDialog"> 新建实验 </el-button>
    </div>

    <el-table v-loading="loading" :data="experiments" class="glass-table">
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="name" label="名称" min-width="160" show-overflow-tooltip />
      <el-table-column prop="type" label="类型" width="110">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ typeLabel(row.type) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="status" label="状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusType(row.status)" size="small">{{ row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="trafficPercent" label="流量" width="90">
        <template #default="{ row }"> {{ row.trafficPercent }}% </template>
      </el-table-column>
      <el-table-column prop="startTime" label="开始时间" width="160" />
      <el-table-column prop="endTime" label="结束时间" width="160" />
      <el-table-column label="操作" width="280" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.status === 'draft' || row.status === 'paused'"
            link
            type="primary"
            @click.stop="start(row.id)"
          >
            启动
          </el-button>
          <el-button v-if="row.status === 'running'" link type="warning" @click.stop="pause(row.id)"> 暂停 </el-button>
          <el-button
            v-if="row.status === 'running' || row.status === 'paused'"
            link
            type="success"
            @click.stop="complete(row.id)"
          >
            完成
          </el-button>
          <el-button link type="primary" :icon="Edit" @click.stop="openEditDialog(row)"> 编辑 </el-button>
          <el-button link type="danger" :icon="Delete" @click.stop="remove(row.id)"> 删除 </el-button>
          <el-button link type="info" :icon="TrendCharts" @click.stop="openMetrics(row)"> 指标 </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新建/编辑实验 -->
    <el-dialog v-model="dialogVisible" :title="isEdit ? '编辑实验' : '新建实验'" width="680px" class="glass-dialog">
      <el-form :model="form" label-position="top">
        <el-form-item label="实验名称" required>
          <el-input v-model="form.name" placeholder="实验名称" />
        </el-form-item>
        <el-form-item label="实验类型" required>
          <el-select v-model="form.type" placeholder="选择类型" style="width: 100%" :disabled="isEdit">
            <el-option label="Prompt" value="prompt" />
            <el-option label="Model" value="model" />
            <el-option label="RAG Param" value="rag_param" />
          </el-select>
        </el-form-item>
        <el-form-item label="流量百分比" required>
          <el-slider v-model="form.trafficPercent" :max="100" show-input />
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="开始时间">
              <el-date-picker v-model="form.startTime" type="datetime" placeholder="开始时间" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="结束时间">
              <el-date-picker v-model="form.endTime" type="datetime" placeholder="结束时间" style="width: 100%" />
            </el-form-item>
          </el-col>
        </el-row>

        <el-divider>Variants（权重之和必须等于 100）</el-divider>
        <div v-for="(v, idx) in form.variants" :key="idx" class="variant-card glass-surface">
          <el-row :gutter="12">
            <el-col :span="8">
              <el-form-item label="名称">
                <el-input v-model="v.name" placeholder="如 control / treatment" />
              </el-form-item>
            </el-col>
            <el-col :span="6">
              <el-form-item label="权重">
                <el-input-number v-model="v.weight" :min="0" :max="100" style="width: 100%" />
              </el-form-item>
            </el-col>
            <el-col :span="6">
              <el-form-item label="状态">
                <el-select v-model="v.status" placeholder="状态">
                  <el-option label="active" value="active" />
                  <el-option label="disabled" value="disabled" />
                </el-select>
              </el-form-item>
            </el-col>
            <el-col :span="4" class="variant-actions">
              <el-button type="danger" :icon="Delete" circle size="small" @click="removeVariant(idx)" />
            </el-col>
          </el-row>

          <!-- Prompt 类型额外字段 -->
          <template v-if="form.type === 'prompt'">
            <el-form-item label="Prompt 模板文件名">
              <el-input v-model="v.promptTemplate" placeholder="如 knowledge_qa_v1" />
            </el-form-item>
          </template>

          <!-- Model 类型额外字段 -->
          <template v-if="form.type === 'model'">
            <el-row :gutter="12">
              <el-col :span="12">
                <el-form-item label="模型名称">
                  <el-input v-model="v.modelName" placeholder="如 qwen-plus" />
                </el-form-item>
              </el-col>
              <el-col :span="12">
                <el-form-item label="Temperature">
                  <el-input-number v-model="v.temperature" :min="0" :max="2" :step="0.1" style="width: 100%" />
                </el-form-item>
              </el-col>
            </el-row>
          </template>

          <!-- RAG Param 类型额外字段 -->
          <template v-if="form.type === 'rag_param'">
            <el-form-item label="RAG 参数覆盖 JSON">
              <el-input
                v-model="v.ragParamOverrides"
                type="textarea"
                :rows="2"
                placeholder='{"rag.vector_top_k": 10}'
              />
            </el-form-item>
          </template>
        </div>
        <el-button :icon="Plus" @click="addVariant"> 添加 Variant </el-button>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submit">保存</el-button>
      </template>
    </el-dialog>

    <!-- 指标面板 -->
    <el-dialog v-model="metricsVisible" title="实验指标" width="720px" class="glass-dialog">
      <div v-if="selectedExperiment" class="metrics-body">
        <h4>{{ selectedExperiment.name }}</h4>
        <el-table :data="metricsRows" class="glass-table">
          <el-table-column prop="variantName" label="Variant" min-width="120" />
          <el-table-column prop="impressionCount" label="曝光数" width="100" />
          <el-table-column prop="avgResponseTimeMs" label="平均响应时间" width="130" />
          <el-table-column prop="fallbackRate" label="兜底率" width="110">
            <template #default="{ row }"> {{ formatRate(row.fallbackRate) }} </template>
          </el-table-column>
          <el-table-column prop="positiveRate" label="好评率" width="110">
            <template #default="{ row }"> {{ formatRate(row.positiveRate) }} </template>
          </el-table-column>
        </el-table>
      </div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, computed } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Edit, Delete, TrendCharts } from '@element-plus/icons-vue'
import { experimentApi, type AbExperiment, type AbExperimentVariant, type AbExperimentMetrics } from '@/api/experiment'

const loading = ref(false)
const submitting = ref(false)
const dialogVisible = ref(false)
const metricsVisible = ref(false)
const isEdit = ref(false)

const experiments = ref<AbExperiment[]>([])
const selectedExperiment = ref<AbExperiment | null>(null)
const metrics = ref<AbExperimentMetrics | null>(null)

const emptyVariant = (): AbExperimentVariant => ({
  name: '',
  weight: 50,
  status: 'active',
  modelName: '',
  temperature: 0.7,
  promptTemplate: '',
  ragParamOverrides: '',
})

const form = reactive<AbExperiment>({
  name: '',
  type: 'prompt',
  trafficPercent: 50,
  status: 'draft',
  variants: [emptyVariant(), emptyVariant()],
})

const metricsRows = computed(() => {
  if (!selectedExperiment.value || !metrics.value) return []
  return selectedExperiment.value.variants.map((v) => {
    const latency = metrics.value?.latencyMetrics[v.id || 0] || {}
    const feedback = metrics.value?.feedbackDistribution[v.id || 0] || {}
    return {
      variantName: v.name,
      impressionCount: latency.impressionCount || 0,
      avgResponseTimeMs: latency.avgResponseTimeMs || 0,
      fallbackRate: latency.fallbackRate || 0,
      positiveRate: feedback.positiveRate || 0,
    }
  })
})

const typeLabel = (type?: string) => {
  const map: Record<string, string> = { prompt: 'Prompt', model: 'Model', rag_param: 'RAG Param' }
  return map[type || ''] || type
}

const statusType = (status?: string): 'success' | 'warning' | 'info' | undefined => {
  const s = status?.toLowerCase() || ''
  if (s === 'running') return 'success'
  if (s === 'paused') return 'warning'
  if (s === 'completed') return 'info'
  return undefined
}

const formatRate = (v?: number) => {
  if (v === undefined || v === null) return '—'
  return `${(v * 100).toFixed(2)}%`
}

const resetForm = () => {
  form.name = ''
  form.type = 'prompt'
  form.trafficPercent = 50
  form.startTime = undefined
  form.endTime = undefined
  form.status = 'draft'
  form.variants = [emptyVariant(), emptyVariant()]
}

const openCreateDialog = () => {
  isEdit.value = false
  resetForm()
  dialogVisible.value = true
}

const openEditDialog = (row: AbExperiment) => {
  isEdit.value = true
  Object.assign(form, row)
  dialogVisible.value = true
}

const addVariant = () => {
  form.variants.push(emptyVariant())
}

const removeVariant = (idx: number) => {
  if (form.variants.length <= 1) {
    ElMessage.warning('至少保留一个 variant')
    return
  }
  form.variants.splice(idx, 1)
}

const validateForm = () => {
  if (!form.name.trim()) {
    ElMessage.warning('请输入实验名称')
    return false
  }
  const totalWeight = form.variants.reduce((sum, v) => sum + (v.weight || 0), 0)
  if (totalWeight !== 100) {
    ElMessage.warning(`variant 权重之和必须等于 100，当前=${totalWeight}`)
    return false
  }
  for (const v of form.variants) {
    if (!v.name.trim()) {
      ElMessage.warning('请填写所有 variant 名称')
      return false
    }
  }
  return true
}

const submit = async () => {
  if (!validateForm()) return
  submitting.value = true
  try {
    const payload: AbExperiment = {
      ...form,
      variants: form.variants.map((v) => ({
        ...v,
        // 空字符串转为 undefined，避免后端 JSON 解析异常
        modelName: v.modelName || undefined,
        promptTemplate: v.promptTemplate || undefined,
        ragParamOverrides: v.ragParamOverrides || undefined,
      })),
    }
    if (isEdit.value && form.id) {
      await experimentApi.updateExperiment(form.id, payload)
    } else {
      await experimentApi.createExperiment(payload)
    }
    ElMessage.success('保存成功')
    dialogVisible.value = false
    await loadExperiments()
  } finally {
    submitting.value = false
  }
}

const remove = async (id?: number) => {
  if (!id) return
  try {
    await ElMessageBox.confirm('确认删除该实验？', '提示', { type: 'warning' })
    await experimentApi.deleteExperiment(id)
    ElMessage.success('删除成功')
    await loadExperiments()
  } catch {
    // 取消删除
  }
}

const start = async (id?: number) => {
  if (!id) return
  await experimentApi.startExperiment(id)
  ElMessage.success('已启动')
  await loadExperiments()
}

const pause = async (id?: number) => {
  if (!id) return
  await experimentApi.pauseExperiment(id)
  ElMessage.success('已暂停')
  await loadExperiments()
}

const complete = async (id?: number) => {
  if (!id) return
  await experimentApi.completeExperiment(id)
  ElMessage.success('已完成')
  await loadExperiments()
}

const openMetrics = async (row: AbExperiment) => {
  if (!row.id) return
  selectedExperiment.value = row
  metrics.value = await experimentApi.getMetrics(row.id)
  metricsVisible.value = true
}

const loadExperiments = async () => {
  loading.value = true
  try {
    experiments.value = await experimentApi.listExperiments()
  } finally {
    loading.value = false
  }
}

onMounted(loadExperiments)
</script>

<style scoped>
.page-container {
  padding: 24px;
  height: 100%;
  overflow-y: auto;
}
.page-header {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 20px;
}
.page-h2 {
  margin: 0 0 6px;
  font-size: 24px;
  font-weight: 700;
}
.page-desc {
  margin: 0;
  color: var(--text-secondary);
  font-size: 14px;
}
.gradient-text {
  background: var(--brand-gradient);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
}
.variant-card {
  padding: 16px;
  border-radius: 16px;
  margin-bottom: 14px;
}
.variant-actions {
  display: flex;
  align-items: flex-end;
  justify-content: flex-end;
  padding-bottom: 18px;
}
.metrics-body h4 {
  margin: 0 0 16px;
  font-size: 18px;
  color: var(--text-primary);
}
</style>
