<template>
  <div class="page-container notes-page">
    <PageHeader
      eyebrow="Studio · Notes"
      title="笔记"
      subtitle="Markdown 笔记，用 [[标题]] 互相链接，自动维护反向链接；问答与 Skill 的结果都能一键存进来。"
    >
      <el-button type="primary" :icon="Plus" :loading="creating" @click="createNote()">新建笔记</el-button>
    </PageHeader>

    <div class="layout">
      <!-- 列表 -->
      <aside class="fg-panel list">
        <el-input
          v-model="keyword"
          :prefix-icon="Search"
          placeholder="搜索标题或正文"
          clearable
          size="small"
          @input="debouncedLoad"
        />
        <div class="seg">
          <button :class="{ on: status === 'ACTIVE' }" @click="setStatus('ACTIVE')">笔记</button>
          <button :class="{ on: status === 'ARCHIVED' }" @click="setStatus('ARCHIVED')">归档</button>
        </div>
        <div v-if="tags.length" class="tags">
          <button class="fg-chip" :class="{ 'is-active': !tag }" @click="setTag('')">全部</button>
          <button
            v-for="t in tags"
            :key="t.tag"
            class="fg-chip"
            :class="{ 'is-active': tag === t.tag }"
            @click="setTag(t.tag)"
          >
            #{{ t.tag }} <small>{{ t.count }}</small>
          </button>
        </div>
        <div v-loading="loading" class="list-body">
          <button
            v-for="n in notes"
            :key="n.id"
            class="note-item"
            :class="{ on: n.id === note?.id }"
            @click="open(n.id!)"
          >
            <strong>{{ n.title }}</strong>
            <span class="summary">{{ n.summary || '空白笔记' }}</span>
            <span class="fg-meta">{{ formatRelative(n.updateTime) }}</span>
          </button>
          <div v-if="!loading && !notes.length" class="fg-empty">
            <el-icon><Notebook /></el-icon>
            <h4>{{ keyword || tag ? '没有匹配的笔记' : status === 'ARCHIVED' ? '归档为空' : '还没有笔记' }}</h4>
          </div>
        </div>
      </aside>

      <!-- 编辑器 -->
      <section v-if="note" class="fg-panel editor">
        <div class="editor-head">
          <input v-model="draft.title" class="title-input" maxlength="200" placeholder="笔记标题" @input="markDirty" />
          <div class="head-actions">
            <span class="fg-meta save-state">{{ saveState }}</span>
            <div class="seg small">
              <button :class="{ on: mode === 'edit' }" @click="mode = 'edit'">编辑</button>
              <button :class="{ on: mode === 'preview' }" @click="mode = 'preview'">预览</button>
            </div>
            <el-dropdown trigger="click" @command="onCommand">
              <button class="fg-icon-btn">
                <el-icon><More /></el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="summarize" :icon="MagicStick">AI 生成摘要</el-dropdown-item>
                  <el-dropdown-item command="archive" :icon="Box">{{
                    note.status === 'ARCHIVED' ? '取消归档' : '归档'
                  }}</el-dropdown-item>
                  <el-dropdown-item command="delete" :icon="Delete" divided>删除</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </div>

        <el-select
          v-model="draft.tags"
          multiple
          filterable
          allow-create
          default-first-option
          :reserve-keyword="false"
          :multiple-limit="10"
          placeholder="添加标签"
          size="small"
          class="tag-select"
          @change="markDirty"
        >
          <el-option v-for="t in tags" :key="t.tag" :label="t.tag" :value="t.tag" />
        </el-select>

        <div v-if="showSummary" class="summary-box">
          <el-icon><MagicStick /></el-icon>
          <span>{{ note.summary }}</span>
        </div>

        <div v-show="mode === 'edit'" class="edit-wrap">
          <div class="edit-toolbar">
            <el-select
              v-model="linkPick"
              filterable
              size="small"
              placeholder="插入 [[双链]]"
              class="link-pick"
              @change="insertLink"
            >
              <el-option v-for="n in linkCandidates" :key="n.id" :label="n.title" :value="n.title" />
            </el-select>
            <span class="fg-meta">Ctrl/⌘ + S 保存 · 停止输入 1.5 秒自动保存</span>
          </div>
          <textarea
            ref="textareaRef"
            v-model="draft.content"
            class="md-input"
            placeholder="# 开始书写&#10;&#10;用 [[另一篇笔记]] 建立链接，链接到不存在的标题时可一键创建。"
            spellcheck="false"
            @input="markDirty"
            @keydown="onKeydown"
          />
        </div>
        <div v-show="mode === 'preview'" class="md-body preview" @click="onPreviewClick" v-html="previewHtml" />
        <div v-if="mode === 'preview' && !draft.content" class="fg-empty">
          <h4>空白笔记</h4>
          <el-button size="small" @click="mode = 'edit'">开始编辑</el-button>
        </div>
      </section>

      <section v-else class="fg-panel editor">
        <div class="fg-empty tall">
          <el-icon><Notebook /></el-icon>
          <h4>选择一篇笔记，或新建</h4>
          <p>问答页、Skill 运行结果、Agent 对话都可以直接「存为笔记」。</p>
        </div>
      </section>

      <!-- 链接面板 -->
      <aside v-if="note" class="fg-panel links">
        <div class="fg-panel-head">
          <div>
            <h3>链接</h3>
            <p>保存后刷新</p>
          </div>
        </div>
        <p class="eyebrow">出链 · {{ detail?.outgoing.length || 0 }}</p>
        <ul class="link-list">
          <li v-for="l in detail?.outgoing" :key="`o-${l.title}`">
            <button v-if="l.noteId" @click="open(l.noteId)">
              <strong>{{ l.title }}</strong>
              <span>{{ l.summary }}</span>
            </button>
            <button v-else class="missing" @click="createNote(l.title)">
              <strong>{{ l.title }}</strong>
              <span>尚未创建 · 点击创建</span>
            </button>
          </li>
          <li v-if="!detail?.outgoing.length" class="none">正文中还没有 [[链接]]</li>
        </ul>
        <p class="eyebrow">反向链接 · {{ detail?.backlinks.length || 0 }}</p>
        <ul class="link-list">
          <li v-for="l in detail?.backlinks" :key="`b-${l.noteId}`">
            <button @click="open(l.noteId!)">
              <strong>{{ l.title }}</strong>
              <span>{{ l.summary }}</span>
            </button>
          </li>
          <li v-if="!detail?.backlinks.length" class="none">还没有笔记链接到这里</li>
        </ul>
      </aside>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted, onBeforeUnmount, nextTick } from 'vue'
import { useRoute, useRouter, onBeforeRouteLeave } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, Notebook, More, MagicStick, Box, Delete } from '@element-plus/icons-vue'
import PageHeader from '@/components/shell/PageHeader.vue'
import { noteApi, parseTags, type Note, type NoteDetail } from '@/api/studio'
import { renderNoteMarkdown, formatRelative } from '@/utils/markdown'

const route = useRoute()
const router = useRouter()

// ---------- 列表 ----------
const notes = ref<Note[]>([])
const allTitles = ref<{ id: number; title: string }[]>([])
const tags = ref<{ tag: string; count: number }[]>([])
const loading = ref(false)
const keyword = ref('')
const tag = ref('')
const status = ref<'ACTIVE' | 'ARCHIVED'>('ACTIVE')

async function loadList() {
  loading.value = true
  try {
    const res = await noteApi.list({
      keyword: keyword.value || undefined,
      tag: tag.value || undefined,
      status: status.value,
      size: 100,
    })
    notes.value = res.records || []
  } catch {
    notes.value = []
  } finally {
    loading.value = false
  }
}

async function loadMeta() {
  try {
    const [t, all] = await Promise.all([noteApi.tags(), noteApi.list({ size: 100 })])
    tags.value = t || []
    allTitles.value = (all.records || []).map((n) => ({ id: n.id!, title: n.title }))
  } catch {
    /* 标签与标题索引只用于辅助功能 */
  }
}

let searchTimer: ReturnType<typeof setTimeout> | undefined
function debouncedLoad() {
  clearTimeout(searchTimer)
  searchTimer = setTimeout(loadList, 300)
}

function setStatus(s: 'ACTIVE' | 'ARCHIVED') {
  status.value = s
  loadList()
}

function setTag(t: string) {
  tag.value = t
  loadList()
}

// ---------- 当前笔记 ----------
const note = ref<Note | null>(null)
const detail = ref<NoteDetail | null>(null)
const draft = reactive({ title: '', content: '', tags: [] as string[] })
const mode = ref<'edit' | 'preview'>('preview')
const dirty = ref(false)
const saving = ref(false)
const creating = ref(false)
const lastSaved = ref<number | null>(null)
/** AI 摘要在正文未改动前保持有效，正文一改就交回后端自动截取 */
const aiSummaryValid = ref(false)
const textareaRef = ref<HTMLTextAreaElement>()

const titleSet = computed(() => new Set(allTitles.value.map((n) => n.title)))
/** 自动截取的摘要只是正文开头，没必要重复展示；只展示真正概括过的摘要 */
const showSummary = computed(() => {
  const summary = note.value?.summary
  if (!summary) return false
  const plain = (s: string) => s.replace(/[^\p{L}\p{N}]/gu, '')
  const head = plain(summary.replace(/(\.\.\.|…)$/, ''))
  return !head || !plain(draft.content).startsWith(head)
})
const previewHtml = computed(() => renderNoteMarkdown(draft.content, titleSet.value))
const linkCandidates = computed(() => allTitles.value.filter((n) => n.id !== note.value?.id))
const saveState = computed(() => {
  if (saving.value) return '保存中…'
  if (dirty.value) return '未保存'
  if (lastSaved.value) return '已保存'
  return note.value?.updateTime ? `更新于 ${formatRelative(note.value.updateTime)}` : ''
})

let openSeq = 0
async function open(id: number) {
  if (note.value?.id === id) return
  const seq = ++openSeq
  await flush()
  try {
    const d = await noteApi.detail(id)
    if (seq !== openSeq) return
    applyDetail(d)
    mode.value = d.note.content ? 'preview' : 'edit'
    if (route.params.id !== String(id)) router.replace(`/notes/${id}`)
  } catch {
    if (seq !== openSeq) return
    note.value = null
    detail.value = null
    if (route.params.id) router.replace('/notes')
  }
}

function applyDetail(d: NoteDetail) {
  detail.value = d
  note.value = d.note
  draft.title = d.note.title
  draft.content = d.note.content || ''
  draft.tags = parseTags(d.note.tags)
  dirty.value = false
  lastSaved.value = null
  aiSummaryValid.value = false
}

let autosaveTimer: ReturnType<typeof setTimeout> | undefined
let contentAtLoad = ''
watch(
  () => note.value?.id,
  () => {
    contentAtLoad = draft.content
  }
)

function markDirty() {
  dirty.value = true
  if (draft.content !== contentAtLoad) aiSummaryValid.value = false
  clearTimeout(autosaveTimer)
  autosaveTimer = setTimeout(save, 1500)
}

async function save() {
  clearTimeout(autosaveTimer)
  if (!note.value?.id || !dirty.value || saving.value) return
  const title = draft.title.trim()
  if (!title || title.includes('[[') || title.includes(']]')) {
    ElMessage.warning('标题不能为空，也不能包含 [[ ]]')
    return
  }
  saving.value = true
  const id = note.value.id
  const sentContent = draft.content
  let saved: Note
  try {
    saved = await noteApi.update(id, {
      title,
      content: sentContent,
      tags: JSON.stringify(draft.tags),
      summary: aiSummaryValid.value ? note.value.summary : undefined,
      status: note.value.status,
    })
  } finally {
    saving.value = false
  }
  if (draft.content === sentContent) dirty.value = false
  lastSaved.value = Date.now()
  contentAtLoad = sentContent
  if (note.value?.id === id) {
    note.value = { ...note.value, ...saved, content: draft.content }
    detail.value = await noteApi.detail(id).catch(() => detail.value)
  }
  await Promise.all([loadList(), loadMeta()])
}

async function flush() {
  if (dirty.value) await save()
}

async function createNote(title?: string) {
  await flush()
  creating.value = true
  try {
    const base = title || '未命名笔记'
    let name = base
    for (let i = 2; !title && titleSet.value.has(name); i++) name = `${base} ${i}`
    const created = await noteApi.create({ title: name, content: title ? `# ${title}\n\n` : '' })
    status.value = 'ACTIVE'
    await Promise.all([loadList(), loadMeta()])
    await open(created.id!)
    mode.value = 'edit'
    await nextTick()
    textareaRef.value?.focus()
  } finally {
    creating.value = false
  }
}

async function onCommand(cmd: string) {
  if (!note.value?.id) return
  const id = note.value.id
  if (cmd === 'summarize') {
    await flush()
    const updated = await noteApi.summarize(id)
    note.value = { ...note.value, summary: updated.summary }
    aiSummaryValid.value = true
    contentAtLoad = draft.content
    ElMessage.success('摘要已更新')
    loadList()
  } else if (cmd === 'archive') {
    note.value.status = note.value.status === 'ARCHIVED' ? 'ACTIVE' : 'ARCHIVED'
    dirty.value = true
    await save()
    ElMessage.success(note.value?.status === 'ARCHIVED' ? '已归档' : '已恢复')
  } else if (cmd === 'delete') {
    await ElMessageBox.confirm(`删除「${note.value.title}」？链接到它的笔记会显示为未创建。`, '删除笔记', {
      type: 'warning',
    })
    await noteApi.remove(id)
    dirty.value = false
    note.value = null
    detail.value = null
    router.replace('/notes')
    ElMessage.success('已删除')
    await Promise.all([loadList(), loadMeta()])
  }
}

// ---------- 编辑辅助 ----------
const linkPick = ref('')

function insertLink(title: string) {
  if (!title) return
  const el = textareaRef.value
  const text = `[[${title}]]`
  if (el) {
    const start = el.selectionStart ?? draft.content.length
    const end = el.selectionEnd ?? start
    draft.content = draft.content.slice(0, start) + text + draft.content.slice(end)
    nextTick(() => {
      el.focus()
      el.setSelectionRange(start + text.length, start + text.length)
    })
  } else {
    draft.content += text
  }
  linkPick.value = ''
  markDirty()
}

function onKeydown(e: KeyboardEvent) {
  if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 's') {
    e.preventDefault()
    save()
  }
}

async function onPreviewClick(e: MouseEvent) {
  const a = (e.target as HTMLElement).closest('a[data-note]') as HTMLAnchorElement | null
  if (!a) return
  e.preventDefault()
  const title = a.dataset.note || ''
  const target = allTitles.value.find((n) => n.title === title)
  if (target) {
    await open(target.id)
    return
  }
  await ElMessageBox.confirm(`笔记「${title}」还不存在，现在创建吗？`, '创建链接笔记', { confirmButtonText: '创建' })
  await createNote(title)
}

function onBeforeUnload(e: BeforeUnloadEvent) {
  if (dirty.value) e.preventDefault()
}

onBeforeRouteLeave(async () => {
  await flush()
})

watch(
  () => route.params.id,
  (id) => {
    if (id && Number(id) !== note.value?.id) open(Number(id))
  }
)

onMounted(async () => {
  window.addEventListener('beforeunload', onBeforeUnload)
  await Promise.all([loadList(), loadMeta()])
  const id = Number(route.params.id)
  if (id) await open(id)
  else if (notes.value[0]?.id) await open(notes.value[0].id)
})

onBeforeUnmount(() => {
  window.removeEventListener('beforeunload', onBeforeUnload)
  clearTimeout(autosaveTimer)
  clearTimeout(searchTimer)
})
</script>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr) 260px;
  gap: 14px;
  align-items: start;
}

.list {
  padding: 12px;
  display: flex;
  flex-direction: column;
  gap: 10px;
  position: sticky;
  top: 0;
}

.seg {
  display: inline-flex;
  padding: 3px;
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
  border: 1px solid var(--hairline);
}

.seg button {
  flex: 1;
  height: 26px;
  padding: 0 12px;
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--text-secondary);
  font-size: 12.5px;
  cursor: pointer;
}

.seg button.on {
  background: var(--bg-elevated);
  color: var(--text-primary);
  box-shadow: var(--shadow-sm);
  font-weight: 600;
}

.list > .seg {
  display: flex;
}

.tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
}

.tags .fg-chip {
  height: 24px;
  padding: 0 9px;
  font-size: 12px;
}

.list-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-height: 120px;
  max-height: calc(100vh - 340px);
  overflow-y: auto;
}

.note-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: 10px;
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.note-item:hover {
  background: var(--bg-hover);
}

.note-item.on {
  background: var(--accent-soft);
}

.note-item strong {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.note-item .summary {
  font-size: 12px;
  color: var(--text-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.editor {
  min-height: 620px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.editor-head {
  display: flex;
  align-items: center;
  gap: 12px;
}

.title-input {
  flex: 1;
  min-width: 0;
  border: 0;
  outline: none;
  background: transparent;
  font-size: 22px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.save-state {
  min-width: 56px;
  text-align: right;
}

.tag-select {
  max-width: 480px;
}

.summary-box {
  display: flex;
  gap: 8px;
  padding: 10px 12px;
  border-radius: var(--radius-md);
  background: var(--accent-soft);
  color: var(--text-secondary);
  font-size: 13px;
  line-height: 1.55;
}

.summary-box .el-icon {
  margin-top: 3px;
  color: var(--accent);
  flex-shrink: 0;
}

.edit-wrap {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.edit-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.link-pick {
  width: 220px;
}

.md-input {
  flex: 1;
  min-height: 460px;
  padding: 14px 16px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  color: var(--text-primary);
  font-family: var(--font-mono);
  font-size: 13.5px;
  line-height: 1.7;
  resize: vertical;
  outline: none;
  transition: border-color var(--dur-fast);
}

.md-input:focus {
  border-color: var(--accent);
}

.preview {
  flex: 1;
  min-height: 460px;
}

.preview :deep(a.wikilink) {
  padding: 0 2px;
  border-radius: 4px;
  background: var(--accent-soft);
  color: var(--accent);
  text-decoration: none;
}

.preview :deep(a.wikilink.missing) {
  background: transparent;
  color: var(--text-tertiary);
  text-decoration: underline dashed;
}

.links {
  position: sticky;
  top: 0;
}

.links .eyebrow {
  margin: 14px 0 6px;
}

.link-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.link-list button {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 8px 10px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  text-align: left;
  cursor: pointer;
}

.link-list button:hover {
  border-color: var(--accent);
}

.link-list strong {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.link-list span {
  font-size: 12px;
  color: var(--text-tertiary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.link-list .missing {
  border-style: dashed;
}

.link-list .missing strong {
  color: var(--text-secondary);
}

.link-list .none {
  font-size: 12px;
  color: var(--text-tertiary);
}

.tall {
  flex: 1;
}

@media (max-width: 1200px) {
  .layout {
    grid-template-columns: 260px minmax(0, 1fr);
  }

  .links {
    grid-column: 2;
    position: static;
  }
}

@media (max-width: 860px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .links {
    grid-column: auto;
  }

  .list {
    position: static;
  }
}
</style>
