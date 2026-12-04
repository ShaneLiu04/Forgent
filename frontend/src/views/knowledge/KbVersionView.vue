<template>
  <div class="kb-version-page page-container">
    <!-- 顶部面包屑与标题 -->
    <div class="version-header">
      <div class="breadcrumb">
        <el-button link :icon="ArrowLeft" @click="router.push('/knowledge')">返回知识库</el-button>
        <span class="breadcrumb-divider">/</span>
        <span class="breadcrumb-current">版本管理</span>
      </div>
      <div class="version-title">
        <h2>{{ kbName }}</h2>
        <el-tag v-if="currentVersion" type="success" size="small" effect="dark">生效中 v{{ currentVersion.versionNo }}</el-tag>
      </div>
    </div>

    <!-- 统计卡 -->
    <div class="stat-strip">
      <div
        v-for="(s, idx) in statCards"
        :key="s.label"
        class="stat-item"
        :style="{ 'animation-delay': `${idx * 0.08}s` }"
      >
        <div class="stat-icon-wrap" :style="{ background: s.bg, border: `1px solid ${s.border}` }">
          <el-icon size="16" :color="s.color"><component :is="s.icon" /></el-icon>
        </div>
        <div>
          <div class="stat-val" :style="{ color: s.color }">{{ s.value }}</div>
          <div class="stat-lbl">{{ s.label }}</div>
        </div>
      </div>
    </div>

    <!-- 工具栏 -->
    <div class="toolbar">
      <div class="toolbar-left">
        <el-select v-model="filterStatus" placeholder="全部状态" clearable size="default" style="width: 130px" @change="loadVersions">
          <el-option label="已发布" value="published" />
          <el-option label="草稿" value="draft" />
          <el-option label="已归档" value="archived" />
          <el-option label="失败" value="failed" />
        </el-select>
        <el-button :icon="Refresh" circle @click="loadVersions" />
      </div>
      <el-button type="primary" @click="openUploadVersion">
        <el-icon><Upload /></el-icon>上传新版本
      </el-button>
    </div>

    <!-- 版本列表表格 -->
    <div v-loading="loading" class="version-table-wrap">
      <el-table
        :data="versionList"
        stripe
        class="liquid-table"
        @row-click="(row: KbVersion) => openDetailDialog(row)"
      >
        <el-table-column label="版本号" width="100" sortable :sort-method="sortByVersionNo">
          <template #default="{ row }">
            <span class="version-no">v{{ row.versionNo }}</span>
          </template>
        </el-table-column>

        <el-table-column label="版本标签" width="140">
          <template #default="{ row }">
            <span class="version-label">{{ row.versionLabel || '-' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="状态" width="120">
          <template #default="{ row }">
            <el-tag :type="getStatusType(row.status)" size="small" effect="light">
              {{ getStatusLabel(row.status) }}
            </el-tag>
            <el-tag v-if="isCurrentVersion(row)" type="success" size="small" effect="dark" class="current-tag">生效中</el-tag>
          </template>
        </el-table-column>

        <el-table-column label="文件哈希" min-width="200">
          <template #default="{ row }">
            <el-tooltip :content="row.fileHash" placement="top">
              <span class="file-hash">{{ row.fileHash }}</span>
            </el-tooltip>
          </template>
        </el-table-column>

        <el-table-column label="变更摘要" min-width="200">
          <template #default="{ row }">
            <span class="change-summary">{{ row.changeSummary || '无变更描述' }}</span>
          </template>
        </el-table-column>

        <el-table-column label="创建时间" width="160" sortable prop="createTime">
          <template #default="{ row }">
            {{ formatDate(row.createTime) }}
          </template>
        </el-table-column>

        <el-table-column label="操作" width="220" fixed="right">
          <template #default="{ row }">
            <el-button
              v-if="row.status === 'draft'"
              type="primary"
              size="small"
              @click.stop="handlePublish(row)"
            >发布</el-button>
            <el-button
              v-if="row.status === 'published' && !isCurrentVersion(row)"
              size="small"
              @click.stop="handleRollback(row)"
            >回滚</el-button>
            <el-button
              size="small"
              @click.stop="openDiffDialog(row)"
            >对比</el-button>
            <el-button
              size="small"
              link
              :icon="View"
              @click.stop="openDetailDialog(row)"
            >详情</el-button>
          </template>
        </el-table-column>
      </el-table>

      <!-- 分页 -->
      <div class="pagination">
        <el-pagination
          v-model:current-page="currentPage"
          v-model:page-size="pageSize"
          :total="total"
          background
          layout="total, prev, pager, next, sizes"
          :page-sizes="[10, 20, 50]"
          @current-change="loadVersions"
          @size-change="loadVersions"
        />
      </div>
    </div>

    <!-- 空状态 -->
    <div v-if="!loading && versionList.length === 0" class="empty-state">
      <el-icon size="48" color="var(--text-quaternary)"><DocumentCopy /></el-icon>
      <p class="empty-title">暂无版本记录</p>
      <p class="empty-desc">上传文档后，系统将自动创建版本记录</p>
    </div>

    <!-- 版本详情弹窗 -->
    <el-dialog v-model="detailDialogVisible" title="版本详情" width="520px" class="liquid-dialog">
      <div v-if="selectedVersion" class="detail-grid">
        <div class="detail-row span2">
          <span class="detail-key">版本标签</span>
          <span class="detail-val">{{ selectedVersion.versionLabel || '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-key">版本号</span>
          <span class="detail-val">v{{ selectedVersion.versionNo }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-key">状态</span>
          <span class="detail-val">
            <el-tag :type="getStatusType(selectedVersion.status)" size="small">{{ getStatusLabel(selectedVersion.status) }}</el-tag>
          </span>
        </div>
        <div class="detail-row">
          <span class="detail-key">文件大小</span>
          <span class="detail-val">{{ formatFileSize(selectedVersion.fileSize) }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-key">切片数量</span>
          <span class="detail-val" style="color: var(--brand-blue); font-weight: 700">{{ selectedVersion.chunkCount ?? '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-key">文件哈希</span>
          <span class="detail-val file-hash">{{ selectedVersion.fileHash }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-key">创建人</span>
          <span class="detail-val">{{ selectedVersion.creator || '-' }}</span>
        </div>
        <div class="detail-row">
          <span class="detail-key">创建时间</span>
          <span class="detail-val">{{ formatDate(selectedVersion.createTime) }}</span>
        </div>
        <div v-if="selectedVersion.effectiveTime" class="detail-row">
          <span class="detail-key">生效时间</span>
          <span class="detail-val">{{ formatDate(selectedVersion.effectiveTime) }}</span>
        </div>
        <div class="detail-row span2">
          <span class="detail-key">变更摘要</span>
          <span class="detail-val">{{ selectedVersion.changeSummary || '无' }}</span>
        </div>
      </div>
    </el-dialog>

    <!-- Diff 对比弹窗 -->
    <el-dialog v-model="diffDialogVisible" title="版本对比" width="900px" class="liquid-dialog" destroy-on-close>
      <div v-if="diffLoading" v-loading="diffLoading" class="diff-loading" />
      <template v-else>
        <div class="diff-info">
          <span class="diff-label">{{ diffOldLabel }}</span>
          <el-icon><Right /></el-icon>
          <span class="diff-label">{{ diffNewLabel }}</span>
        </div>
        <VersionDiff
          :old-text="diffOldText"
          :new-text="diffNewText"
          :old-label="diffOldLabel"
          :new-label="diffNewLabel"
        />
      </template>
    </el-dialog>

    <!-- 上传新版本弹窗 -->
    <el-dialog v-model="uploadDialogVisible" title="上传新版本" width="480px" class="liquid-dialog" :close-on-click-modal="false">
      <el-form label-width="90px">
        <el-form-item label="版本文件">
          <div class="drop-zone" :class="{ 'has-file': !!uploadFile }" @click="triggerFileInput">
            <input ref="fileInputRef" type="file" accept=".pdf,.docx,.txt,.md,.markdown" style="display: none" @change="handleFileChange" />
            <template v-if="!uploadFile">
              <el-icon size="28" color="var(--text-tertiary)"><UploadFilled /></el-icon>
              <div class="drop-text">点击选择新版本文件</div>
            </template>
            <template v-else>
              <div class="file-selected-name">{{ uploadFile.name }}</div>
              <div class="file-selected-size">{{ formatFileSize(uploadFile.size) }}</div>
            </template>
          </div>
        </el-form-item>
        <el-form-item label="版本标签">
          <el-input v-model="uploadForm.versionLabel" placeholder="如 v2.0" />
        </el-form-item>
        <el-form-item label="变更摘要">
          <el-input v-model="uploadForm.changeSummary" type="textarea" :rows="3" placeholder="描述本次更新内容" />
        </el-form-item>
        <el-form-item v-if="uploading">
          <el-progress :percentage="uploadProgress" color="var(--brand-blue)" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="uploadDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="submitUpload">上传</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowLeft,
  Refresh,
  Upload,
  UploadFilled,
  View,
  DocumentCopy,
  Right,
} from '@element-plus/icons-vue'
import { kbVersionApi, type KbVersion } from '@/api/kbVersion'
import { knowledgeApi } from '@/api/knowledge'
import VersionDiff from '@/components/knowledge/VersionDiff.vue'

const route = useRoute()
const router = useRouter()

const kbId = computed(() => Number(route.params.kbId))

// 状态
const loading = ref(false)
const versionList = ref<KbVersion[]>([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)
const filterStatus = ref('')
const kbName = ref('知识库')
const currentVersionId = ref<number | null>(null)
const currentVersion = computed<KbVersion | undefined>(() =>
  versionList.value.find((v) => v.id === currentVersionId.value)
)

const detailDialogVisible = ref(false)
const selectedVersion = ref<KbVersion | null>(null)

const diffDialogVisible = ref(false)
const diffLoading = ref(false)
const diffOldText = ref('')
const diffNewText = ref('')
const diffOldLabel = ref('旧版本')
const diffNewLabel = ref('新版本')

const uploadDialogVisible = ref(false)
const uploading = ref(false)
const uploadProgress = ref(0)
const uploadFile = ref<File | null>(null)
const fileInputRef = ref<HTMLInputElement>()
const uploadForm = ref({ versionLabel: '', changeSummary: '' })

// 获取知识库信息
const loadKbInfo = async () => {
  try {
    const kb = await knowledgeApi.getById(kbId.value)
    kbName.value = kb.name
    currentVersionId.value = kb.currentVersionId ?? null
  } catch {
    /* 忽略错误，使用默认值 */
  }
}

// 获取版本列表
const loadVersions = async () => {
  loading.value = true
  try {
    const res = await kbVersionApi.getVersions(kbId.value, currentPage.value, pageSize.value, filterStatus.value || undefined)
    versionList.value = res.records || []
    total.value = res.total || 0
  } catch (err) {
    ElMessage.error('获取版本列表失败')
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await loadKbInfo()
  await loadVersions()
})

watch(() => route.params.kbId, async () => {
  if (kbId.value) {
    currentPage.value = 1
    await loadKbInfo()
    await loadVersions()
  }
})

// 统计
const statCards = computed(() => {
  const totalCnt = total.value
  const pubCnt = versionList.value.filter((v) => v.status === 'published').length
  const draftCnt = versionList.value.filter((v) => v.status === 'draft').length
  const chunks = versionList.value.reduce((s, v) => s + (v.chunkCount ?? 0), 0)
  return [
    {
      label: '版本总数',
      value: totalCnt,
      icon: 'DocumentCopy',
      color: 'var(--brand-blue)',
      bg: 'rgba(10,132,255,0.1)',
      border: 'rgba(10,132,255,0.2)',
    },
    {
      label: '已发布',
      value: pubCnt,
      icon: 'CircleCheck',
      color: 'var(--brand-green)',
      bg: 'rgba(48,209,88,0.1)',
      border: 'rgba(48,209,88,0.2)',
    },
    {
      label: '草稿',
      value: draftCnt,
      icon: 'EditPen',
      color: 'var(--warning)',
      bg: 'rgba(255,159,10,0.1)',
      border: 'rgba(255,159,10,0.2)',
    },
    {
      label: '总切片数',
      value: chunks,
      icon: 'Document',
      color: 'var(--brand-indigo)',
      bg: 'rgba(94,92,230,0.1)',
      border: 'rgba(94,92,230,0.2)',
    },
  ]
})

const isCurrentVersion = (v: KbVersion) => v.id === currentVersionId.value

const getStatusType = (s: string) => {
  const m: Record<string, string> = { published: 'success', draft: 'info', archived: 'info', failed: 'danger' }
  return (m[s] || 'info') as any
}

const getStatusLabel = (s: string) => {
  const m: Record<string, string> = { published: '已发布', draft: '草稿', archived: '已归档', failed: '失败' }
  return m[s] || s
}

const sortByVersionNo = (a: KbVersion, b: KbVersion) => a.versionNo - b.versionNo

const handlePublish = async (row: KbVersion) => {
  try {
    await ElMessageBox.confirm(`确认发布版本 v${row.versionNo}？发布后该版本将成为生效版本。`, '确认发布', { type: 'info' })
    await kbVersionApi.publishVersion(kbId.value, row.id)
    ElMessage.success('版本已发布')
    await loadVersions()
    await loadKbInfo()
  } catch (err) {
    if (err !== 'cancel') {
      ElMessage.error('发布失败')
    }
  }
}

const handleRollback = async (row: KbVersion) => {
  try {
    await ElMessageBox.confirm(`确认回滚到版本 v${row.versionNo}？当前生效版本将被替换。`, '确认回滚', { type: 'warning' })
    await kbVersionApi.rollbackVersion(kbId.value, row.id)
    ElMessage.success('已回滚到指定版本')
    await loadVersions()
    await loadKbInfo()
  } catch (err) {
    if (err !== 'cancel') {
      ElMessage.error('回滚失败')
    }
  }
}

// 详情弹窗
const openDetailDialog = (row: KbVersion) => {
  selectedVersion.value = row
  detailDialogVisible.value = true
}

// Diff 对比弹窗
const openDiffDialog = async (row: KbVersion) => {
  diffDialogVisible.value = true
  diffLoading.value = true
  try {
    // 找到上一个版本作为对比基准
    const currentIndex = versionList.value.findIndex((v) => v.id === row.id)
    const prevVersion = currentIndex > 0 ? versionList.value[currentIndex - 1] : null

    if (prevVersion) {
      diffOldLabel.value = `v${prevVersion.versionNo}`
      diffNewLabel.value = `v${row.versionNo}`
      // 优先使用后端 diff API
      try {
        const res = await kbVersionApi.getVersionDiff(kbId.value, prevVersion.id, row.id)
        diffOldText.value = res.diffLines.map((l) => l.content).join('\n') || '（无内容）'
        diffNewText.value = diffOldText.value
      } catch {
        // 回退：使用变更摘要作为 diff 文本
        diffOldText.value = prevVersion.changeSummary || '（无变更描述）'
        diffNewText.value = row.changeSummary || '（无变更描述）'
      }
    } else {
      diffOldLabel.value = '初始版本'
      diffNewLabel.value = `v${row.versionNo}`
      diffOldText.value = '（无前一版本）'
      diffNewText.value = row.changeSummary || '（无变更描述）'
    }
  } finally {
    diffLoading.value = false
  }
}

// 上传新版本
const openUploadVersion = () => {
  uploadDialogVisible.value = true
  uploadFile.value = null
  uploadForm.value = { versionLabel: '', changeSummary: '' }
  uploadProgress.value = 0
}

const triggerFileInput = () => fileInputRef.value?.click()
const handleFileChange = (e: Event) => {
  const f = (e.target as HTMLInputElement).files?.[0]
  if (f) uploadFile.value = f
}

const submitUpload = async () => {
  if (!uploadFile.value) {
    ElMessage.warning('请选择文件')
    return
  }
  uploading.value = true
  try {
    await knowledgeApi.uploadVersion(
      kbId.value,
      uploadFile.value,
      uploadForm.value.versionLabel,
      uploadForm.value.changeSummary,
      (pct) => {
        uploadProgress.value = pct
      }
    )
    ElMessage.success('新版本上传成功')
    uploadDialogVisible.value = false
    await loadVersions()
  } catch {
    ElMessage.error('上传失败')
  } finally {
    uploading.value = false
  }
}

// 工具函数
const formatFileSize = (bytes: number) => {
  if (!bytes) return '-'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}

const formatDate = (d: string) => {
  if (!d) return '-'
  return new Date(d).toLocaleDateString('zh-CN', { year: 'numeric', month: 'short', day: 'numeric', hour: '2-digit', minute: '2-digit' })
}
</script>

<style scoped>
.kb-version-page {
  display: flex;
  flex-direction: column;
  gap: 16px;
  overflow-y: auto;
}

/* 面包屑与标题 */
.version-header {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.breadcrumb {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 13px;
  color: var(--text-secondary);
}

.breadcrumb-divider {
  color: var(--text-quaternary);
}

.breadcrumb-current {
  color: var(--text-primary);
  font-weight: 500;
}

.version-title {
  display: flex;
  align-items: center;
  gap: 12px;
}

.version-title h2 {
  font-size: 20px;
  font-weight: 700;
  color: var(--text-primary);
  margin: 0;
}

/* 统计条 */
.stat-strip {
  display: flex;
  gap: 12px;
  flex-wrap: wrap;
}

.stat-item {
  flex: 1;
  min-width: 140px;
  display: flex;
  align-items: center;
  gap: 12px;
  background: var(--glass-bg);
  backdrop-filter: blur(30px) saturate(160%);
  -webkit-backdrop-filter: blur(30px) saturate(160%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  padding: 14px 16px;
  transition: all 0.4s var(--ease-spring);
  animation: liquid-fade-in-up 0.6s var(--ease-spring) forwards;
  opacity: 0;
  position: relative;
  overflow: hidden;
}

.stat-item:hover {
  background: var(--glass-bg-hover);
  border-color: var(--glass-border-bright);
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
}

.stat-item::before {
  content: '';
  position: absolute;
  inset: 0;
  border-radius: inherit;
  padding: 1.5px;
  background: linear-gradient(
    180deg,
    rgba(255, 255, 255, 0.3) 0%,
    rgba(255, 255, 255, 0.05) 50%,
    rgba(255, 255, 255, 0) 100%
  );
  -webkit-mask:
    linear-gradient(#fff 0 0) content-box,
    linear-gradient(#fff 0 0);
  -webkit-mask-composite: xor;
  mask-composite: exclude;
  pointer-events: none;
}

.stat-icon-wrap {
  width: 36px;
  height: 36px;
  border-radius: var(--radius-sm);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.stat-val {
  font-size: 22px;
  font-weight: 800;
  font-family: var(--font-mono);
  line-height: 1;
}

.stat-lbl {
  font-size: 11px;
  color: var(--text-secondary);
  margin-top: 3px;
}

/* 工具栏 */
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  background: var(--glass-bg);
  backdrop-filter: blur(30px) saturate(160%);
  -webkit-backdrop-filter: blur(30px) saturate(160%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  padding: 12px 16px;
  transition: all 0.4s var(--ease-spring);
}

.toolbar:hover {
  border-color: var(--glass-border-bright);
  box-shadow: var(--shadow-sm);
}

.toolbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
}

/* 表格区域 */
.version-table-wrap {
  background: var(--glass-bg);
  backdrop-filter: blur(30px) saturate(160%);
  -webkit-backdrop-filter: blur(30px) saturate(160%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
  padding: 16px;
  transition: all 0.4s var(--ease-spring);
}

.version-table-wrap:hover {
  border-color: var(--glass-border-bright);
  box-shadow: var(--shadow-sm);
}

.version-no {
  font-weight: 700;
  color: var(--text-primary);
  font-family: var(--font-mono);
}

.version-label {
  font-weight: 500;
  color: var(--text-primary);
}

.file-hash {
  font-family: var(--font-mono);
  font-size: 12px;
  color: var(--text-tertiary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 180px;
  display: inline-block;
}

.change-summary {
  color: var(--text-secondary);
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  max-width: 200px;
  display: inline-block;
}

.current-tag {
  margin-left: 6px;
}

/* 表格覆盖 */
.liquid-table :deep(.el-table) {
  background: transparent !important;
}

.liquid-table :deep(.el-table__header-wrapper) {
  background: transparent !important;
}

.liquid-table :deep(.el-table__body-wrapper) {
  background: transparent !important;
}

.liquid-table :deep(.el-table__header) {
  background: transparent !important;
}

.liquid-table :deep(.el-table th.el-table__cell) {
  background: rgba(255, 255, 255, 0.06) !important;
  color: var(--text-secondary) !important;
  font-weight: 600;
  border-bottom: 1px solid var(--glass-border) !important;
}

.liquid-table :deep(.el-table td.el-table__cell) {
  background: transparent !important;
  color: var(--text-primary) !important;
  border-bottom: 1px solid var(--glass-border) !important;
}

.liquid-table :deep(.el-table--striped .el-table__body tr.el-table__row--striped td.el-table__cell) {
  background: rgba(255, 255, 255, 0.03) !important;
}

.liquid-table :deep(.el-table__body tr:hover > td.el-table__cell) {
  background: rgba(255, 255, 255, 0.06) !important;
}

.liquid-table :deep(.el-table__empty-text) {
  color: var(--text-tertiary);
}

/* 分页 */
.pagination {
  display: flex;
  justify-content: flex-end;
  padding: 12px 0 0;
  margin-top: 8px;
  border-top: 1px solid var(--glass-border);
}

/* 空状态 */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 12px;
  padding: 60px;
  text-align: center;
  background: var(--glass-bg);
  backdrop-filter: blur(30px) saturate(160%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-lg);
}

.empty-title {
  font-size: 18px;
  font-weight: 600;
  color: var(--text-secondary);
}

.empty-desc {
  font-size: 13px;
  color: var(--text-tertiary);
  max-width: 300px;
  line-height: 1.6;
}

/* 详情网格 */
.detail-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.detail-row {
  display: flex;
  flex-direction: column;
  gap: 4px;
  padding: 10px 12px;
  background: var(--glass-bg);
  backdrop-filter: blur(20px) saturate(150%);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-md);
  transition: all 0.3s var(--ease-spring);
}

.detail-row:hover {
  background: var(--glass-bg-hover);
  border-color: var(--glass-border-bright);
  transform: translateY(-2px);
}

.detail-row.span2 {
  grid-column: span 2;
}

.detail-key {
  font-size: 11px;
  color: var(--text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.5px;
  font-weight: 600;
}

.detail-val {
  font-size: 13.5px;
  color: var(--text-primary);
}

/* Diff 弹窗 */
.diff-info {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 16px;
  margin-bottom: 16px;
  padding: 10px;
  background: var(--glass-bg);
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-md);
}

.diff-label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  font-family: var(--font-mono);
}

.diff-loading {
  min-height: 200px;
}

/* 上传弹窗 */
.drop-zone {
  width: 100%;
  min-height: 120px;
  border: 2px dashed var(--glass-border);
  border-radius: var(--radius-lg);
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 8px;
  cursor: pointer;
  transition: all 0.3s var(--ease-spring);
  position: relative;
  background: var(--glass-bg);
  backdrop-filter: blur(20px) saturate(150%);
}

.drop-zone:hover {
  border-color: var(--brand-blue);
  background: var(--glass-bg-hover);
  box-shadow: var(--shadow-glow-blue);
}

.drop-zone.has-file {
  border-style: solid;
  border-color: var(--brand-green);
  background: rgba(48, 209, 88, 0.06);
}

.drop-text {
  font-size: 13px;
  color: var(--text-secondary);
}

.file-selected-name {
  font-size: 13px;
  color: var(--text-primary);
  font-weight: 500;
}

.file-selected-size {
  font-size: 11px;
  color: var(--text-secondary);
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

/* 分页覆盖 */
:deep(.el-pagination.is-background .btn-prev),
:deep(.el-pagination.is-background .btn-next),
:deep(.el-pagination.is-background .el-pager li) {
  background: var(--glass-bg) !important;
  backdrop-filter: blur(16px) saturate(140%) !important;
  border: 1px solid var(--glass-border) !important;
  border-radius: var(--radius-md) !important;
  color: var(--text-secondary) !important;
  transition: all 0.3s var(--ease-spring) !important;
}

:deep(.el-pagination.is-background .el-pager li:hover) {
  background: var(--glass-bg-hover) !important;
  border-color: var(--glass-border-bright) !important;
  color: var(--text-primary) !important;
}

:deep(.el-pagination.is-background .el-pager li.is-active) {
  background: var(--brand-gradient) !important;
  border-color: transparent !important;
  color: white !important;
  box-shadow: 0 4px 16px rgba(10, 132, 255, 0.35) !important;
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
