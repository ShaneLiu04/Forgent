<template>
  <div class="page-container">
    <FluidBackground />
    <div class="content-wrapper">
      <h1 class="gradient-text page-title">离线站点导出</h1>

      <LiquidCard class="form-card" variant="thick">
        <el-form :model="form" label-position="top">
          <el-form-item label="站点名称">
            <el-input v-model="form.name" placeholder="例如：Anthropic-Agent-专题-2025Q2" />
          </el-form-item>
          <el-form-item label="来源厂商">
            <el-checkbox-group v-model="form.sources">
              <el-checkbox-button label="anthropic">Anthropic</el-checkbox-button>
              <el-checkbox-button label="openai">OpenAI</el-checkbox-button>
              <el-checkbox-button label="google_deepmind">Google DeepMind</el-checkbox-button>
              <el-checkbox-button label="meta_ai">Meta AI</el-checkbox-button>
            </el-checkbox-group>
          </el-form-item>
          <el-form-item label="标签筛选">
            <el-select v-model="form.tags" multiple placeholder="可选">
              <el-option v-for="tag in allTags" :key="tag" :label="tag" :value="tag" />
            </el-select>
          </el-form-item>
          <el-row :gutter="16">
            <el-col :span="12">
              <el-form-item label="起始日期">
                <el-date-picker v-model="form.since" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
              </el-form-item>
            </el-col>
            <el-col :span="12">
              <el-form-item label="结束日期">
                <el-date-picker v-model="form.until" type="date" value-format="YYYY-MM-DD" style="width: 100%" />
              </el-form-item>
            </el-col>
          </el-row>
          <el-form-item>
            <el-checkbox v-model="form.includeOriginal">包含英文原文</el-checkbox>
          </el-form-item>
          <el-form-item>
            <LiquidButton type="primary" :loading="exporting" @click="startExport">
              {{ exporting ? '生成中...' : '生成离线站点' }}
            </LiquidButton>
          </el-form-item>
        </el-form>
      </LiquidCard>

      <LiquidCard v-if="exportTask" class="result-card" variant="thin">
        <p>导出任务：{{ exportTask.exportId }}</p>
        <p>状态：{{ exportTask.status }}</p>
        <LiquidButton v-if="exportTask.status === 'completed'" type="primary" @click="download">
          下载 ZIP
        </LiquidButton>
      </LiquidCard>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref, onMounted } from 'vue'
import { ElMessage } from 'element-plus'
import FluidBackground from '@/components/liquid/FluidBackground.vue'
import LiquidCard from '@/components/liquid/LiquidCard.vue'
import LiquidButton from '@/components/liquid/LiquidButton.vue'
import { techBlogApi, type ExportTask, type TagStats } from '@/api/techBlog'

const form = reactive({
  name: '',
  sources: [] as string[],
  tags: [] as string[],
  since: '',
  until: '',
  includeOriginal: false,
})

const allTags = ref<string[]>([])
const exporting = ref(false)
const exportTask = ref<ExportTask | null>(null)

const loadTags = async () => {
  try {
    const res = await techBlogApi.getTagStats()
    allTags.value = res.tagDistribution.map((t: TagStats) => t.tag)
  } catch (e) {
    // ignore
  }
}

const startExport = async () => {
  if (!form.name) {
    ElMessage.warning('请输入站点名称')
    return
  }
  exporting.value = true
  try {
    const res = await techBlogApi.export({
      name: form.name,
      sources: form.sources.length ? form.sources : undefined,
      tags: form.tags.length ? form.tags : undefined,
      since: form.since || undefined,
      until: form.until || undefined,
      includeOriginal: form.includeOriginal,
    })
    exportTask.value = res
    pollStatus(res.exportId)
  } catch (e: any) {
    ElMessage.error(e.message || '导出失败')
    exporting.value = false
  }
}

const pollStatus = async (exportId: string) => {
  // 简化轮询：实际应调用状态接口，这里直接允许下载占位
  setTimeout(() => {
    if (exportTask.value) {
      exportTask.value.status = 'completed'
      exporting.value = false
    }
  }, 3000)
}

const download = () => {
  if (exportTask.value) {
    techBlogApi.downloadExport(exportTask.value.exportId)
  }
}

onMounted(loadTags)
</script>

<style scoped>
.content-wrapper {
  position: relative;
  z-index: 1;
  max-width: 800px;
  margin: 0 auto;
  padding: 2rem;
}
.page-title {
  font-size: 2rem;
  margin-bottom: 1.5rem;
}
.form-card {
  margin-bottom: 1rem;
}
.result-card {
  text-align: center;
}
</style>
