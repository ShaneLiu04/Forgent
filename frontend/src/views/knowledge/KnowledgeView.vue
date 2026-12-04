<template>
  <div class="page-container kb">
    <PageHeader eyebrow="知识" title="知识库" subtitle="上传文档后自动解析、切片并建立向量与 BM25 双索引">
      <button class="btn-solid" @click="uploadDialogVisible = true">
        <el-icon size="14"><Upload /></el-icon>
        上传文档
      </button>
    </PageHeader>

    <!-- 概览 -->
    <section class="overview">
      <div v-for="s in statCards" :key="s.label" class="ov">
        <span class="ov-label">{{ s.label }}</span>
        <span class="ov-val mono">{{ s.value.toLocaleString() }}</span>
      </div>
    </section>

    <!-- 工具栏 -->
    <div class="toolbar">
      <el-segmented v-model="filterStatus" :options="statusOptions" @change="loadList" />
      <div class="toolbar-right">
        <div class="search">
          <el-icon size="13"><Search /></el-icon>
          <input v-model="keyword" placeholder="按名称筛选" />
        </div>
        <el-select v-model="filterCategory" placeholder="全部分类" clearable style="width: 140px" @change="loadList">
          <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
        </el-select>
        <button class="icon-btn" title="刷新" @click="loadList">
          <el-icon size="14"><Refresh /></el-icon>
        </button>
      </div>
    </div>

    <!-- 列表 -->
    <div v-loading="loading" class="list">
      <div class="list-head">
        <span>名称</span>
        <span>分类</span>
        <span class="num">切片</span>
        <span class="num">大小</span>
        <span>状态</span>
        <span>更新</span>
        <span />
      </div>
      <div
        v-for="(item, i) in visibleList"
        :key="item.id"
        class="row"
        :style="{ animationDelay: `${i * 35}ms` }"
        @click="openDetail(item)"
      >
        <div class="name-cell">
          <span class="file-badge mono" :class="badgeClass(item.fileType)">{{
            (item.fileType || 'file').toUpperCase()
          }}</span>
          <div class="name-text">
            <span class="name" :title="item.name">{{ item.name }}</span>
            <span class="desc">{{ item.description || '暂无描述' }}</span>
          </div>
        </div>
        <span class="cell muted">{{ getCategoryLabel(item.category) }}</span>
        <span class="cell num mono">{{ item.chunkCount || '—' }}</span>
        <span class="cell num mono muted">{{ formatFileSize(item.fileSize) }}</span>
        <span class="cell">
          <span class="state" :class="item.status">
            <span class="state-dot" />
            {{ getStatusLabel(item.status) }}
          </span>
        </span>
        <span class="cell muted">{{ formatDate(item.updateTime || item.createTime) }}</span>
        <span class="row-actions" @click.stop>
          <el-tooltip content="版本管理" :show-after="400">
            <button class="icon-btn ghost" @click="goToVersions(item.id)">
              <el-icon size="14"><DocumentCopy /></el-icon>
            </button>
          </el-tooltip>
          <el-tooltip v-if="item.status === 'failed'" content="重新处理" :show-after="400">
            <button class="icon-btn ghost" @click="reprocess(item.id)">
              <el-icon size="14"><Refresh /></el-icon>
            </button>
          </el-tooltip>
          <el-tooltip content="删除" :show-after="400">
            <button class="icon-btn ghost danger" @click="deleteItem(item.id)">
              <el-icon size="14"><Delete /></el-icon>
            </button>
          </el-tooltip>
        </span>
      </div>

      <div v-if="!loading && visibleList.length === 0" class="empty">
        <el-icon size="36"><FolderOpened /></el-icon>
        <p class="empty-title">{{ knowledgeList.length ? '没有匹配的文档' : '知识库为空' }}</p>
        <p class="empty-desc">上传文档后，Forgent 会自动解析并建立索引</p>
        <button class="btn-solid" @click="uploadDialogVisible = true">上传文档</button>
      </div>
    </div>

    <div v-if="total > pageSize" class="pagination">
      <el-pagination
        v-model:current-page="currentPage"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next"
        @current-change="loadList"
      />
    </div>

    <!-- 上传 -->
    <el-dialog v-model="uploadDialogVisible" title="上传文档" width="480px" :close-on-click-modal="false">
      <el-form ref="uploadFormRef" :model="uploadForm" :rules="uploadRules" label-position="top" hide-required-asterisk>
        <el-form-item prop="file">
          <div
            class="drop-zone"
            :class="{ dragging: isDragging, 'has-file': !!uploadFile }"
            @dragover.prevent="isDragging = true"
            @dragleave.prevent="isDragging = false"
            @drop.prevent="handleDrop"
            @click="triggerFileInput"
          >
            <input
              ref="fileInputRef"
              type="file"
              accept=".pdf,.docx,.txt,.md,.markdown,.doc"
              style="display: none"
              @change="handleFileChange"
            />
            <template v-if="!uploadFile">
              <el-icon size="26"><UploadFilled /></el-icon>
              <div class="drop-text">拖入文件，或 <span class="drop-link">点击选择</span></div>
              <div class="drop-hint">PDF · DOCX · TXT · Markdown，单文件不超过 50 MB</div>
            </template>
            <template v-else>
              <span class="file-badge mono lg" :class="badgeClass(getFileExt(uploadFile.name))">
                {{ getFileExt(uploadFile.name).toUpperCase() }}
              </span>
              <div class="file-selected-name">{{ uploadFile.name }}</div>
              <div class="file-selected-size mono">{{ formatFileSize(uploadFile.size) }}</div>
              <button class="file-clear" @click.stop="clearFile">
                <el-icon size="13"><Close /></el-icon>
              </button>
            </template>
          </div>
        </el-form-item>
        <el-form-item label="分类" prop="category">
          <el-select v-model="uploadForm.category" placeholder="选择分类" style="width: 100%">
            <el-option v-for="c in categoryOptions" :key="c.value" :label="c.label" :value="c.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="uploadForm.description" type="textarea" :rows="3" placeholder="选填，帮助检索时理解文档" />
        </el-form-item>
        <el-form-item v-if="uploading">
          <div class="upload-progress">
            <div class="progress-info">
              <span>{{ uploadProgress < 100 ? '上传中' : '解析与向量化中' }}</span>
              <span class="mono">{{ uploadProgress }}%</span>
            </div>
            <el-progress :percentage="uploadProgress" :show-text="false" :stroke-width="4" />
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="closeUpload">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="submitUpload">上传</el-button>
      </template>
    </el-dialog>

    <!-- 详情 -->
    <el-dialog v-model="detailVisible" width="600px" :title="currentDoc?.name || '文档详情'">
      <el-tabs v-if="currentDoc" v-model="detailTab">
        <el-tab-pane label="概览" name="info">
          <dl class="facts">
            <div>
              <dt>类型</dt>
              <dd class="mono">{{ currentDoc.fileType?.toUpperCase() || '—' }}</dd>
            </div>
            <div>
              <dt>大小</dt>
              <dd class="mono">{{ formatFileSize(currentDoc.fileSize) }}</dd>
            </div>
            <div>
              <dt>分类</dt>
              <dd>{{ getCategoryLabel(currentDoc.category) }}</dd>
            </div>
            <div>
              <dt>切片</dt>
              <dd class="mono">{{ currentDoc.chunkCount ?? '—' }}</dd>
            </div>
            <div>
              <dt>状态</dt>
              <dd>
                <span class="state" :class="currentDoc.status"
                  ><span class="state-dot" />{{ getStatusLabel(currentDoc.status) }}</span
                >
              </dd>
            </div>
            <div>
              <dt>上传时间</dt>
              <dd>{{ formatDate(currentDoc.createTime) }}</dd>
            </div>
            <div class="wide">
              <dt>描述</dt>
              <dd>{{ currentDoc.description || '暂无' }}</dd>
            </div>
            <div v-if="currentDoc.errorMsg" class="wide">
              <dt>错误</dt>
              <dd class="err">{{ currentDoc.errorMsg }}</dd>
            </div>
          </dl>
        </el-tab-pane>

        <el-tab-pane label="版本" name="versions">
          <div class="version-toolbar">
            <el-button type="primary" size="small" @click="openVersionUpload(currentDoc!.id)">上传新版本</el-button>
            <el-button :icon="Refresh" size="small" circle @click="loadVersions(currentDoc!.id)" />
          </div>
          <div v-loading="versionLoading" class="versions">
            <div v-for="v in versionList" :key="v.id" class="version">
              <div class="version-main">
                <div class="version-title">
                  <span class="version-label">{{ v.versionLabel }}</span>
                  <span class="mono version-no">v{{ v.versionNo }}</span>
                  <el-tag :type="getVersionStatusType(v.status)" size="small">{{
                    getVersionStatusLabel(v.status)
                  }}</el-tag>
                  <el-tag v-if="v.id === currentDoc?.currentVersionId" type="success" size="small">生效中</el-tag>
                </div>
                <div class="version-meta mono">
                  {{ formatFileSize(v.fileSize) }} · {{ v.chunkCount ?? '—' }} 切片 · {{ formatDate(v.createTime) }}
                </div>
                <div v-if="v.changeSummary" class="version-summary">{{ v.changeSummary }}</div>
              </div>
              <div class="version-actions">
                <el-button v-if="v.status === 'draft'" type="primary" size="small" @click="publishVersion(v.id)"
                  >发布</el-button
                >
                <el-button
                  v-if="v.status === 'published' && v.id !== currentDoc?.currentVersionId"
                  size="small"
                  @click="rollbackVersion(v.id)"
                >
                  回滚
                </el-button>
              </div>
            </div>
            <div v-if="!versionLoading && versionList.length === 0" class="muted">暂无版本记录</div>
          </div>
        </el-tab-pane>
      </el-tabs>
    </el-dialog>

    <!-- 新版本 -->
    <el-dialog v-model="versionUploadVisible" title="上传新版本" width="480px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="版本文件">
          <div class="drop-zone" :class="{ 'has-file': !!versionUploadFile }" @click="triggerVersionFileInput">
            <input
              ref="versionFileInputRef"
              type="file"
              accept=".pdf,.docx,.txt,.md,.markdown"
              style="display: none"
              @change="handleVersionFileChange"
            />
            <template v-if="!versionUploadFile">
              <el-icon size="24"><UploadFilled /></el-icon>
              <div class="drop-text">点击选择新版本文件</div>
            </template>
            <template v-else>
              <div class="file-selected-name">{{ versionUploadFile.name }}</div>
              <div class="file-selected-size mono">{{ formatFileSize(versionUploadFile.size) }}</div>
            </template>
          </div>
        </el-form-item>
        <el-form-item label="版本标签">
          <el-input v-model="versionUploadForm.versionLabel" placeholder="例如 v2.0" />
        </el-form-item>
        <el-form-item label="变更摘要">
          <el-input v-model="versionUploadForm.changeSummary" type="textarea" :rows="3" placeholder="本次更新了什么" />
        </el-form-item>
        <el-form-item v-if="versionUploading">
          <el-progress :percentage="versionUploadProgress" :stroke-width="4" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="versionUploadVisible = false">取消</el-button>
        <el-button type="primary" :loading="versionUploading" @click="submitVersionUpload">上传</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, computed, onMounted } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  Refresh,
  Upload,
  Delete,
  FolderOpened,
  UploadFilled,
  Close,
  DocumentCopy,
  Search,
} from '@element-plus/icons-vue'
import { useRouter } from 'vue-router'
import { knowledgeApi, type KnowledgeBase, type KnowledgeVersion } from '@/api/knowledge'
import PageHeader from '@/components/shell/PageHeader.vue'

const router = useRouter()

// 状态
const loading = ref(false)
const knowledgeList = ref<KnowledgeBase[]>([])
const total = ref(0)
const currentPage = ref(1)
const pageSize = ref(20)
const filterCategory = ref('')
const filterStatus = ref('')
const keyword = ref('')
const statusOptions = [
  { label: '全部', value: '' },
  { label: '就绪', value: 'ready' },
  { label: '处理中', value: 'processing' },
  { label: '失败', value: 'failed' },
]

const uploadDialogVisible = ref(false)
const detailVisible = ref(false)
const detailTab = ref('info')
const uploading = ref(false)
const uploadProgress = ref(0)
const uploadFile = ref<File | null>(null)
const isDragging = ref(false)
const fileInputRef = ref<HTMLInputElement>()
const uploadFormRef = ref<FormInstance>()
const currentDoc = ref<KnowledgeBase | null>(null)

const versionLoading = ref(false)
const versionList = ref<KnowledgeVersion[]>([])
const versionUploadVisible = ref(false)
const versionUploading = ref(false)
const versionUploadProgress = ref(0)
const versionUploadFile = ref<File | null>(null)
const versionFileInputRef = ref<HTMLInputElement>()
const versionUploadForm = ref({ versionLabel: '', changeSummary: '' })
const currentKbIdForVersion = ref<number | null>(null)

const uploadForm = ref({ category: '', description: '' })
const uploadRules: FormRules = {
  category: [{ required: true, message: '请选择分类', trigger: 'change' }],
}

// 分类选项
const categoryOptions = [
  { label: '技术文档', value: 'tech' },
  { label: '产品手册', value: 'product' },
  { label: '法律合规', value: 'legal' },
  { label: '财务报告', value: 'finance' },
  { label: '培训资料', value: 'training' },
  { label: '研究报告', value: 'research' },
  { label: '其他', value: 'other' },
]

const statCards = computed(() => {
  const list = knowledgeList.value
  return [
    { label: '文档', value: total.value || list.length },
    { label: '已就绪', value: list.filter((k) => k.status === 'ready').length },
    { label: '处理中', value: list.filter((k) => k.status === 'processing' || k.status === 'uploading').length },
    { label: '切片', value: list.reduce((s, k) => s + (k.chunkCount ?? 0), 0) },
  ]
})

const visibleList = computed(() => {
  const k = keyword.value.trim().toLowerCase()
  return k ? knowledgeList.value.filter((item) => item.name.toLowerCase().includes(k)) : knowledgeList.value
})

const goToVersions = (id: number) => {
  router.push(`/knowledge/${id}/versions`)
}

const loadList = async () => {
  loading.value = true
  try {
    const res = await knowledgeApi.list({
      current: currentPage.value,
      size: pageSize.value,
      category: filterCategory.value || undefined,
      status: filterStatus.value || undefined,
    })
    knowledgeList.value = res.records || res || []
    total.value = res.total ?? knowledgeList.value.length
  } finally {
    loading.value = false
  }
}

onMounted(loadList)

const openDetail = (item: KnowledgeBase) => {
  currentDoc.value = item
  detailTab.value = 'info'
  detailVisible.value = true
  loadVersions(item.id)
}

const loadVersions = async (id: number) => {
  versionLoading.value = true
  try {
    versionList.value = await knowledgeApi.listVersions(id)
  } finally {
    versionLoading.value = false
  }
}

const openVersionUpload = (id: number) => {
  currentKbIdForVersion.value = id
  versionUploadVisible.value = true
  versionUploadFile.value = null
  versionUploadForm.value = { versionLabel: '', changeSummary: '' }
  versionUploadProgress.value = 0
}

const triggerVersionFileInput = () => versionFileInputRef.value?.click()
const handleVersionFileChange = (e: Event) => {
  const f = (e.target as HTMLInputElement).files?.[0]
  if (f) versionUploadFile.value = f
}

const submitVersionUpload = async () => {
  if (!currentKbIdForVersion.value || !versionUploadFile.value) {
    ElMessage.warning('请选择文件')
    return
  }
  versionUploading.value = true
  try {
    await knowledgeApi.uploadVersion(
      currentKbIdForVersion.value,
      versionUploadFile.value,
      versionUploadForm.value.versionLabel,
      versionUploadForm.value.changeSummary,
      (pct) => {
        versionUploadProgress.value = pct
      }
    )
    ElMessage.success('新版本上传成功，正在处理...')
    versionUploadVisible.value = false
    if (currentDoc.value) loadVersions(currentDoc.value.id)
    loadList()
  } finally {
    versionUploading.value = false
  }
}

const publishVersion = async (versionId: number) => {
  if (!currentDoc.value) return
  await knowledgeApi.publishVersion(currentDoc.value.id, versionId)
  ElMessage.success('版本已发布')
  loadVersions(currentDoc.value.id)
  loadList()
}

const rollbackVersion = async (versionId: number) => {
  if (!currentDoc.value) return
  await ElMessageBox.confirm('确认回滚到该版本？当前生效版本将被替换。', '提示', { type: 'warning' })
  await knowledgeApi.rollbackVersion(currentDoc.value.id, versionId)
  ElMessage.success('已回滚到指定版本')
  loadVersions(currentDoc.value.id)
  loadList()
}

const getVersionStatusType = (s: string) => {
  const m: Record<string, string> = { published: 'success', draft: 'info', archived: 'info', failed: 'danger' }
  return (m[s] || 'info') as any
}
const getVersionStatusLabel = (s: string) => {
  const m: Record<string, string> = { published: '已发布', draft: '草稿', archived: '已归档', failed: '失败' }
  return m[s] || s
}

const deleteItem = async (id: number) => {
  await ElMessageBox.confirm('确认删除该知识库？此操作不可恢复。', '警告', { type: 'warning' })
  await knowledgeApi.delete(id)
  ElMessage.success('已删除')
  loadList()
}

const reprocess = async (id: number) => {
  await knowledgeApi.reprocess(id)
  ElMessage.success('已重新提交处理')
  loadList()
}

// 文件上传
const triggerFileInput = () => fileInputRef.value?.click()
const handleFileChange = (e: Event) => {
  const f = (e.target as HTMLInputElement).files?.[0]
  if (f) uploadFile.value = f
}
const handleDrop = (e: DragEvent) => {
  isDragging.value = false
  const f = e.dataTransfer?.files?.[0]
  if (f) uploadFile.value = f
}
const clearFile = () => {
  uploadFile.value = null
  if (fileInputRef.value) fileInputRef.value.value = ''
}
const closeUpload = () => {
  uploadDialogVisible.value = false
  clearFile()
  uploadForm.value = { category: '', description: '' }
  uploadProgress.value = 0
}

const submitUpload = async () => {
  const valid = await uploadFormRef.value?.validate().catch(() => false)
  if (!valid) return
  if (!uploadFile.value) {
    ElMessage.warning('请选择文件')
    return
  }

  uploading.value = true
  uploadProgress.value = 0
  try {
    await knowledgeApi.upload(uploadFile.value, uploadForm.value.category, uploadForm.value.description, (pct) => {
      uploadProgress.value = pct
    })
    ElMessage.success('上传成功！文档正在向量化处理中...')
    closeUpload()
    loadList()
  } catch {
    /* handled */
  } finally {
    uploading.value = false
  }
}

// 工具函数
const getStatusLabel = (s: string) => {
  const m: Record<string, string> = { ready: '就绪', processing: '处理中', uploading: '上传中', failed: '失败' }
  return m[s] || s
}
const getCategoryLabel = (v: string) => categoryOptions.find((c) => c.value === v)?.label || v || '-'
const getFileExt = (name: string) => name.split('.').pop()?.toLowerCase() || ''
const badgeClass = (ext: string) => {
  if (ext === 'pdf') return 'pdf'
  if (['docx', 'doc'].includes(ext)) return 'doc'
  if (['md', 'markdown'].includes(ext)) return 'md'
  return ''
}
const formatFileSize = (bytes: number) => {
  if (!bytes) return '-'
  if (bytes < 1024) return `${bytes} B`
  if (bytes < 1024 * 1024) return `${(bytes / 1024).toFixed(1)} KB`
  return `${(bytes / 1024 / 1024).toFixed(1)} MB`
}
const formatDate = (d: string) => {
  if (!d) return '-'
  return new Date(d).toLocaleDateString('zh-CN', { year: 'numeric', month: 'short', day: 'numeric' })
}
</script>

<style scoped>
.btn-solid {
  height: 34px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 14px;
  border: 0;
  border-radius: 10px;
  background: var(--solid-bg);
  color: var(--solid-fg);
  font: inherit;
  font-size: 13.5px;
  font-weight: 600;
  cursor: pointer;
  transition: transform var(--dur-fast) var(--ease-spring);
}

.btn-solid:active {
  transform: scale(0.98);
}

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

.icon-btn.ghost {
  width: 28px;
  height: 28px;
  border: 0;
  background: transparent;
}

.icon-btn.ghost:hover {
  background: var(--bg-hover);
}

.icon-btn.danger:hover {
  background: var(--danger-soft);
  color: var(--danger);
}

/* 概览 */
.overview {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  margin-bottom: 18px;
}

.ov {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 16px 20px;
  border-right: 1px solid var(--hairline);
}

.ov:last-child {
  border-right: 0;
}

.ov-label {
  font-size: 12.5px;
  color: var(--text-tertiary);
}

.ov-val {
  font-size: 24px;
  font-weight: 600;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

/* 工具栏 */
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
}

.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}

.search {
  height: 32px;
  width: 200px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 10px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-sm);
  background: var(--bg-raised);
  color: var(--text-tertiary);
}

.search input {
  flex: 1;
  min-width: 0;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--text-primary);
  font: inherit;
  font-size: 13px;
}

/* 列表 */
.list {
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  overflow: hidden;
}

.list-head,
.row {
  display: grid;
  grid-template-columns: minmax(0, 2.6fr) 100px 70px 86px 100px 110px 100px;
  align-items: center;
  gap: 12px;
  padding: 0 16px;
}

.list-head {
  height: 38px;
  border-bottom: 1px solid var(--hairline);
  font-size: 12px;
  color: var(--text-tertiary);
}

.row {
  min-height: 62px;
  border-bottom: 1px solid var(--hairline);
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease-out);
  animation: liquid-fade-in-up var(--dur-base) var(--ease-spring) both;
}

.row:last-of-type {
  border-bottom: 0;
}

.row:hover {
  background: var(--bg-hover);
}

.num {
  text-align: right;
}

.name-cell {
  display: flex;
  align-items: center;
  gap: 12px;
  min-width: 0;
}

.file-badge {
  width: 38px;
  height: 38px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  border-radius: 9px;
  background: var(--bg-inset);
  border: 1px solid var(--hairline);
  font-size: 9.5px;
  font-weight: 700;
  letter-spacing: 0.02em;
  color: var(--text-secondary);
}

.file-badge.lg {
  width: 46px;
  height: 46px;
  font-size: 11px;
}

.file-badge.pdf {
  color: #ff5e57;
  background: rgba(255, 94, 87, 0.1);
  border-color: rgba(255, 94, 87, 0.22);
}

.file-badge.doc {
  color: #4f9dff;
  background: rgba(79, 157, 255, 0.1);
  border-color: rgba(79, 157, 255, 0.22);
}

.file-badge.md {
  color: #b38cff;
  background: rgba(179, 140, 255, 0.1);
  border-color: rgba(179, 140, 255, 0.22);
}

.name-text {
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.name {
  font-size: 14px;
  font-weight: 550;
  color: var(--text-primary);
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.desc {
  font-size: 12.5px;
  color: var(--text-tertiary);
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.cell {
  font-size: 13px;
  color: var(--text-primary);
}

.muted {
  color: var(--text-tertiary);
}

.state {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 22px;
  padding: 0 8px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 550;
  background: var(--bg-inset);
  color: var(--text-secondary);
}

.state-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.state.ready {
  background: var(--success-soft);
  color: var(--success);
}

.state.processing,
.state.uploading {
  background: var(--accent-soft);
  color: var(--accent);
}

.state.processing .state-dot,
.state.uploading .state-dot {
  animation: status-pulse 1.2s ease-in-out infinite;
}

.state.failed {
  background: var(--danger-soft);
  color: var(--danger);
}

.row-actions {
  display: flex;
  justify-content: flex-end;
  gap: 2px;
  opacity: 0;
  transition: opacity var(--dur-fast) var(--ease-out);
}

.row:hover .row-actions {
  opacity: 1;
}

.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 56px 20px;
  color: var(--text-tertiary);
}

.empty-title {
  margin: 8px 0 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.empty-desc {
  margin: 0 0 14px;
  font-size: 13px;
}

.pagination {
  display: flex;
  justify-content: center;
  margin-top: 18px;
}

/* 上传 */
.drop-zone {
  position: relative;
  width: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
  padding: 28px 16px;
  border: 1.5px dashed var(--hairline-strong);
  border-radius: var(--radius-md);
  background: var(--bg-inset);
  color: var(--text-tertiary);
  cursor: pointer;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    background var(--dur-fast) var(--ease-out);
}

.drop-zone:hover,
.drop-zone.dragging {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.drop-zone.has-file {
  border-style: solid;
}

.drop-text {
  font-size: 13.5px;
  color: var(--text-secondary);
}

.drop-link {
  color: var(--accent);
  font-weight: 550;
}

.drop-hint {
  font-size: 12px;
}

.file-selected-name {
  font-size: 13.5px;
  font-weight: 550;
  color: var(--text-primary);
}

.file-selected-size {
  font-size: 12px;
}

.file-clear {
  position: absolute;
  top: 8px;
  right: 8px;
  width: 24px;
  height: 24px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 6px;
  background: var(--bg-hover);
  color: var(--text-secondary);
  cursor: pointer;
}

.upload-progress {
  width: 100%;
}

.progress-info {
  display: flex;
  justify-content: space-between;
  margin-bottom: 6px;
  font-size: 12.5px;
  color: var(--text-secondary);
}

/* 详情 */
.facts {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 1px;
  margin: 0;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--hairline);
  overflow: hidden;
}

.facts > div {
  padding: 12px 14px;
  background: var(--bg-raised);
}

.facts .wide {
  grid-column: span 2;
}

.facts dt {
  font-size: 12px;
  color: var(--text-tertiary);
}

.facts dd {
  margin: 4px 0 0;
  font-size: 13.5px;
  color: var(--text-primary);
}

.facts .err {
  color: var(--danger);
}

.version-toolbar {
  display: flex;
  gap: 8px;
  margin-bottom: 12px;
}

.versions {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 80px;
}

.version {
  display: flex;
  align-items: flex-start;
  gap: 12px;
  padding: 12px 14px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
}

.version-main {
  flex: 1;
  min-width: 0;
}

.version-title {
  display: flex;
  align-items: center;
  gap: 8px;
}

.version-label {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.version-no,
.version-meta {
  font-size: 11.5px;
  color: var(--text-tertiary);
}

.version-meta {
  margin-top: 4px;
}

.version-summary {
  margin-top: 6px;
  font-size: 12.5px;
  color: var(--text-secondary);
}

@media (max-width: 1100px) {
  .list-head,
  .row {
    grid-template-columns: minmax(0, 1fr) 100px 110px;
  }

  .list-head > :nth-child(2),
  .list-head > :nth-child(3),
  .list-head > :nth-child(4),
  .list-head > :nth-child(6),
  .row > :nth-child(2),
  .row > :nth-child(3),
  .row > :nth-child(4),
  .row > :nth-child(6) {
    display: none;
  }

  .overview {
    grid-template-columns: repeat(2, 1fr);
  }
}
</style>
