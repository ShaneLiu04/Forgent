<template>
  <div class="page-container">
    <PageHeader
      eyebrow="Studio · Outputs"
      title="输出中心"
      subtitle="Skill、Agent、任务指挥产出的报告与材料集中在这里，可编辑、转成笔记或挂进 Wiki。"
    >
      <el-input
        v-model="keyword"
        :prefix-icon="Search"
        placeholder="搜索标题"
        clearable
        class="search"
        @input="debouncedLoad"
      />
      <el-button type="primary" :icon="Plus" @click="openEditor()">新建</el-button>
    </PageHeader>

    <div class="chips">
      <button
        v-for="t in types"
        :key="t.value"
        class="fg-chip"
        :class="{ 'is-active': outputType === t.value }"
        @click="setType(t.value)"
      >
        {{ t.label }}
      </button>
    </div>

    <div v-loading="loading" class="list">
      <article v-for="o in outputs" :key="o.id" class="row" @click="openPreview(o)">
        <span class="type-icon"
          ><el-icon><component :is="typeMeta(o.outputType).icon" /></el-icon
        ></span>
        <div class="row-main">
          <strong>{{ o.title }}</strong>
          <span class="fg-meta"
            >{{ typeMeta(o.outputType).label }} · {{ sourceLabel(o.sourceType) }} ·
            {{ formatRelative(o.createTime) }}</span
          >
        </div>
        <span v-if="o.status && o.status !== 'READY'" class="pill-tag">{{ o.status }}</span>
        <div class="row-actions" @click.stop>
          <button class="fg-icon-btn ghost" title="编辑" @click="openEditor(o)">
            <el-icon><EditPen /></el-icon>
          </button>
          <button class="fg-icon-btn ghost danger" title="删除" @click="remove(o)">
            <el-icon><Delete /></el-icon>
          </button>
        </div>
      </article>
      <div v-if="!loading && !outputs.length" class="fg-empty">
        <el-icon><Files /></el-icon>
        <h4>{{ keyword || outputType ? '没有匹配的产出' : '还没有产出' }}</h4>
        <p>在 Skills 市场或 Agent Studio 运行后点击「存到输出中心」。</p>
      </div>
      <el-pagination
        v-if="total > size"
        v-model:current-page="page"
        :page-size="size"
        :total="total"
        layout="prev, pager, next"
        class="pager"
        @current-change="load"
      />
    </div>

    <el-drawer v-model="previewOpen" :title="previewing?.title" size="720px" destroy-on-close>
      <template v-if="previewing">
        <p class="fg-meta">
          {{ typeMeta(previewing.outputType).label }} · {{ sourceLabel(previewing.sourceType) }} ·
          {{ previewing.createTime }}
        </p>
        <div
          v-loading="previewLoading"
          class="md-body preview"
          v-html="renderMarkdown(previewing.content || '_（无内容）_')"
        />
        <div class="drawer-actions">
          <el-button :icon="Notebook" :loading="converting" @click="toNote">存为笔记</el-button>
          <el-button :icon="EditPen" @click="openEditor(previewing)">编辑</el-button>
        </div>
      </template>
    </el-drawer>

    <el-dialog v-model="editorOpen" :title="form.id ? '编辑产出' : '新建产出'" width="680px" destroy-on-close>
      <el-form label-position="top">
        <div class="form-row">
          <el-form-item label="标题" required class="grow">
            <el-input v-model="form.title" maxlength="200" />
          </el-form-item>
          <el-form-item label="类型">
            <el-select v-model="form.outputType" style="width: 140px">
              <el-option v-for="t in types.slice(1)" :key="t.value" :label="t.label" :value="t.value" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="内容（Markdown）">
          <el-input v-model="form.content" type="textarea" :rows="14" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editorOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" :disabled="!form.title?.trim()" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, type Component } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  Search,
  Plus,
  EditPen,
  Delete,
  Files,
  Notebook,
  Document,
  Tickets,
  Share,
  Collection,
  DataAnalysis,
} from '@element-plus/icons-vue'
import { notifySaved } from '@/utils/notify'
import PageHeader from '@/components/shell/PageHeader.vue'
import { outputApi, noteApi, type GeneratedOutput } from '@/api/studio'
import { renderMarkdown, formatRelative } from '@/utils/markdown'

const types: { value: string; label: string; icon: Component }[] = [
  { value: '', label: '全部', icon: Files },
  { value: 'report', label: '报告', icon: Document },
  { value: 'quiz', label: '测验', icon: Tickets },
  { value: 'mindmap', label: '思维导图', icon: Share },
  { value: 'flashcard', label: '闪卡', icon: Collection },
  { value: 'ppt', label: '演示稿', icon: DataAnalysis },
]
const typeMeta = (t?: string) => types.find((x) => x.value === t && x.value) || { label: t || '其他', icon: Files }

const SOURCE_LABEL: Record<string, string> = {
  skill: 'Skill',
  agent: 'Agent',
  craft: '任务指挥',
  chat: '智能问答',
  manual: '手动',
}
const sourceLabel = (s?: string) => SOURCE_LABEL[s || 'manual'] || s || '手动'

const outputs = ref<GeneratedOutput[]>([])
const loading = ref(false)
const keyword = ref('')
const outputType = ref('')
const page = ref(1)
const size = 20
const total = ref(0)

async function load() {
  loading.value = true
  try {
    const res = await outputApi.list({
      outputType: outputType.value || undefined,
      keyword: keyword.value || undefined,
      page: page.value,
      size,
    })
    outputs.value = res.records || []
    total.value = res.total || 0
  } catch {
    outputs.value = []
  } finally {
    loading.value = false
  }
}

let timer: ReturnType<typeof setTimeout> | undefined
function debouncedLoad() {
  clearTimeout(timer)
  timer = setTimeout(() => {
    page.value = 1
    load()
  }, 300)
}

function setType(t: string) {
  outputType.value = t
  page.value = 1
  load()
}

// ---------- 预览 ----------
const previewOpen = ref(false)
const previewLoading = ref(false)
const previewing = ref<GeneratedOutput | null>(null)
const converting = ref(false)

async function openPreview(o: GeneratedOutput) {
  previewing.value = o
  previewOpen.value = true
  if (o.content == null) {
    previewLoading.value = true
    try {
      previewing.value = await outputApi.get(o.id!)
    } finally {
      previewLoading.value = false
    }
  }
}

async function toNote() {
  if (!previewing.value) return
  converting.value = true
  try {
    const note = await noteApi.create({
      title: previewing.value.title.replace(/\[\[|\]\]/g, '').slice(0, 200),
      content: previewing.value.content || '',
      outputReferences: JSON.stringify([previewing.value.id]),
    })
    notifySaved('已存为笔记', `/notes/${note.id}`)
  } finally {
    converting.value = false
  }
}

// ---------- 编辑 ----------
const editorOpen = ref(false)
const saving = ref(false)
const form = reactive<GeneratedOutput>({ title: '', outputType: 'report', content: '' })

function openEditor(o?: GeneratedOutput) {
  Object.assign(
    form,
    o ? { ...o } : { id: undefined, title: '', outputType: 'report', content: '', sourceType: 'manual' }
  )
  editorOpen.value = true
}

async function save() {
  saving.value = true
  try {
    if (form.id) {
      await outputApi.update(form.id, { ...form })
      if (previewing.value?.id === form.id) previewing.value = { ...previewing.value, ...form }
    } else {
      await outputApi.create({ ...form, sourceType: 'manual' })
    }
    ElMessage.success('已保存')
    editorOpen.value = false
    await load()
  } finally {
    saving.value = false
  }
}

async function remove(o: GeneratedOutput) {
  await ElMessageBox.confirm(`删除「${o.title}」？引用它的 Wiki 页面会显示为不可访问。`, '删除产出', {
    type: 'warning',
  })
  await outputApi.remove(o.id!)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
</script>

<style scoped>
.search {
  width: 220px;
}

.chips {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
  margin-bottom: 16px;
}

.list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  min-height: 200px;
}

.row {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 14px 16px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  cursor: pointer;
  transition:
    border-color var(--dur-fast),
    transform var(--dur-base) var(--ease-spring);
}

.row:hover {
  border-color: var(--hairline-strong);
  transform: translateY(-1px);
}

.type-icon {
  width: 36px;
  height: 36px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  border-radius: 10px;
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 17px;
}

.row-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.row-main strong {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-actions {
  display: flex;
  gap: 2px;
  opacity: 0;
  transition: opacity var(--dur-fast);
}

.row:hover .row-actions {
  opacity: 1;
}

.pager {
  justify-content: center;
  margin-top: 8px;
}

.preview {
  margin-top: 12px;
}

.drawer-actions {
  display: flex;
  gap: 8px;
  margin-top: 20px;
  padding-top: 14px;
  border-top: 1px solid var(--hairline);
}

.form-row {
  display: flex;
  gap: 12px;
}

.grow {
  flex: 1;
}
</style>
