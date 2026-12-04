<template>
  <div class="page-container">
    <!-- 空间列表 -->
    <template v-if="!wiki">
      <PageHeader
        eyebrow="Studio · Wiki"
        title="Wiki"
        subtitle="把零散的笔记、产出和资料组织成可导航的知识空间：页面树、拖拽排序、引用即同步。"
      >
        <el-button type="primary" :icon="Plus" @click="openWikiEditor()">新建空间</el-button>
      </PageHeader>
      <div v-loading="loading" class="wiki-grid">
        <article
          v-for="(w, i) in wikis"
          :key="w.id"
          class="wiki-card"
          :style="{ animationDelay: `${Math.min(i, 12) * 30}ms` }"
          @click="router.push(`/wiki/${w.id}`)"
        >
          <span class="wiki-icon">{{ w.name.slice(0, 1) }}</span>
          <h3>{{ w.name }}</h3>
          <p>{{ w.description || '暂无描述' }}</p>
          <div v-if="w.tags?.length" class="wiki-tags">
            <span v-for="t in w.tags" :key="t" class="pill-tag">#{{ t }}</span>
          </div>
          <footer>
            <span class="fg-meta">{{ w.pageCount }} 个页面 · {{ formatRelative(w.updateTime) }}</span>
          </footer>
        </article>
        <div v-if="!loading && !wikis.length" class="fg-empty span-all">
          <el-icon><Collection /></el-icon>
          <h4>还没有知识空间</h4>
          <p>例如「RAG 学习」「项目 X 文档」，把相关笔记和产出挂进来。</p>
          <el-button size="small" @click="openWikiEditor()">新建第一个空间</el-button>
        </div>
      </div>
    </template>

    <!-- 空间详情 -->
    <template v-else>
      <PageHeader eyebrow="Studio · Wiki" :title="wiki.name" :subtitle="wiki.description || undefined">
        <el-button :icon="ArrowLeft" @click="router.push('/wiki')">全部空间</el-button>
        <el-button :icon="EditPen" @click="openWikiEditor(wiki)">设置</el-button>
        <el-button type="primary" :icon="Plus" @click="openPageCreator(0)">新建页面</el-button>
      </PageHeader>

      <div class="layout">
        <aside class="fg-panel tree-panel">
          <div class="fg-panel-head">
            <div>
              <h3>页面</h3>
              <p>拖拽调整层级与顺序</p>
            </div>
          </div>
          <el-tree
            v-if="tree.length"
            ref="treeRef"
            :data="tree"
            node-key="id"
            :props="{ label: 'title', children: 'children' }"
            draggable
            highlight-current
            default-expand-all
            :expand-on-click-node="false"
            class="page-tree"
            @node-click="(d: WikiPageNode) => openPage(d.id)"
            @node-drop="onDrop"
          >
            <template #default="{ data }">
              <span class="tree-node">
                <el-icon class="type-icon"><component :is="typeMeta(data.pageType).icon" /></el-icon>
                <span class="tree-title">{{ data.title }}</span>
                <span class="tree-actions" @click.stop>
                  <el-tooltip content="添加子页面" placement="top">
                    <button class="fg-icon-btn ghost mini" @click="openPageCreator(data.id)">
                      <el-icon><Plus /></el-icon>
                    </button>
                  </el-tooltip>
                </span>
              </span>
            </template>
          </el-tree>
          <div v-else class="fg-empty">
            <el-icon><Document /></el-icon>
            <h4>空间还是空的</h4>
            <el-button size="small" @click="openPageCreator(0)">新建页面</el-button>
          </div>
        </aside>

        <section v-loading="pageLoading" class="fg-panel page-panel">
          <template v-if="page">
            <div class="page-head">
              <div class="page-title">
                <span class="pill-tag">
                  <el-icon><component :is="typeMeta(page.pageType).icon" /></el-icon>{{ typeMeta(page.pageType).label }}
                </span>
                <input v-if="editing" v-model="pageDraft.title" class="title-input" maxlength="200" />
                <h2 v-else>{{ page.title }}</h2>
              </div>
              <div class="page-actions">
                <template v-if="editing">
                  <el-button size="small" @click="editing = false">取消</el-button>
                  <el-button size="small" type="primary" :loading="savingPage" @click="savePage">保存</el-button>
                </template>
                <template v-else>
                  <el-button
                    v-if="page.pageType === 'note'"
                    size="small"
                    :icon="Notebook"
                    @click="router.push(`/notes/${page.refId}`)"
                    >打开笔记</el-button
                  >
                  <el-button
                    v-if="page.pageType === 'doc' || page.pageType === 'link'"
                    size="small"
                    :icon="EditPen"
                    @click="startEdit"
                    >编辑</el-button
                  >
                  <el-button size="small" :icon="Plus" @click="openPageCreator(page.id!)">子页面</el-button>
                  <button class="fg-icon-btn danger" title="删除页面" @click="removePage">
                    <el-icon><Delete /></el-icon>
                  </button>
                </template>
              </div>
            </div>
            <p class="fg-meta">更新于 {{ formatRelative(page.updateTime) }}</p>

            <template v-if="editing">
              <el-input
                v-if="page.pageType === 'link'"
                v-model="pageDraft.content"
                placeholder="https://"
                class="link-input"
              />
              <textarea
                v-else
                v-model="pageDraft.content"
                class="md-input"
                spellcheck="false"
                placeholder="Markdown 正文"
              />
            </template>
            <template v-else>
              <a
                v-if="page.pageType === 'link'"
                :href="page.content"
                target="_blank"
                rel="noopener noreferrer"
                class="link-card"
              >
                <el-icon><Link /></el-icon>
                <span>{{ page.content }}</span>
              </a>
              <div
                v-else-if="page.content"
                class="md-body wiki-body"
                @click="onBodyClick"
                v-html="
                  page.pageType === 'note'
                    ? renderNoteMarkdown(page.content, noteTitleSet)
                    : renderMarkdown(page.content)
                "
              />
              <div v-else class="fg-empty">
                <h4>空白页面</h4>
                <el-button size="small" @click="startEdit">开始编辑</el-button>
              </div>
            </template>
          </template>
          <div v-else class="fg-empty tall">
            <el-icon><Collection /></el-icon>
            <h4>从左侧选择页面</h4>
          </div>
        </section>
      </div>
    </template>

    <!-- 空间设置 -->
    <el-dialog v-model="wikiEditorOpen" :title="wikiForm.id ? '空间设置' : '新建空间'" width="520px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="wikiForm.name" maxlength="100" placeholder="例如：RAG 学习" />
        </el-form-item>
        <el-form-item label="描述">
          <el-input v-model="wikiForm.description" type="textarea" :rows="3" maxlength="500" />
        </el-form-item>
        <el-form-item label="标签">
          <el-select
            v-model="wikiTags"
            multiple
            filterable
            allow-create
            default-first-option
            :reserve-keyword="false"
            :multiple-limit="10"
            placeholder="输入后回车"
            class="full"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button v-if="wikiForm.id" type="danger" plain class="left" @click="removeWiki">删除空间</el-button>
        <el-button @click="wikiEditorOpen = false">取消</el-button>
        <el-button type="primary" :loading="savingWiki" :disabled="!wikiForm.name?.trim()" @click="saveWiki"
          >保存</el-button
        >
      </template>
    </el-dialog>

    <!-- 新建页面 -->
    <el-dialog v-model="creatorOpen" title="新建页面" width="520px" destroy-on-close>
      <el-form label-position="top">
        <el-form-item label="类型">
          <div class="type-picker">
            <button
              v-for="t in pageTypes"
              :key="t.value"
              type="button"
              :class="{ on: newPage.pageType === t.value }"
              @click="setNewType(t.value)"
            >
              <el-icon><component :is="t.icon" /></el-icon>
              <strong>{{ t.label }}</strong>
              <small>{{ t.hint }}</small>
            </button>
          </div>
        </el-form-item>
        <el-form-item v-if="newPage.pageType === 'note'" label="选择笔记" required>
          <el-select v-model="newPage.refId" filterable placeholder="搜索笔记" class="full" :loading="refLoading">
            <el-option v-for="n in noteOptions" :key="n.id" :label="n.title" :value="n.id!" />
          </el-select>
        </el-form-item>
        <el-form-item v-if="newPage.pageType === 'output'" label="选择产出" required>
          <el-select
            v-model="newPage.refId"
            filterable
            placeholder="搜索输出中心的内容"
            class="full"
            :loading="refLoading"
          >
            <el-option v-for="o in outputOptions" :key="o.id" :label="o.title" :value="o.id!" />
          </el-select>
        </el-form-item>
        <el-form-item :label="isRefType ? '标题（留空则沿用原标题）' : '标题'" :required="!isRefType">
          <el-input v-model="newPage.title" maxlength="200" />
        </el-form-item>
        <el-form-item v-if="newPage.pageType === 'link'" label="链接地址" required>
          <el-input v-model="newPage.content" placeholder="https://" />
        </el-form-item>
        <p v-if="newPage.parentId" class="hint">将作为「{{ parentTitle }}」的子页面</p>
      </el-form>
      <template #footer>
        <el-button @click="creatorOpen = false">取消</el-button>
        <el-button type="primary" :loading="creatingPage" :disabled="!canCreatePage" @click="createPage"
          >创建</el-button
        >
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, watch, onMounted, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, ArrowLeft, EditPen, Delete, Document, Notebook, Files, Link, Collection } from '@element-plus/icons-vue'
import PageHeader from '@/components/shell/PageHeader.vue'
import {
  wikiApi,
  noteApi,
  outputApi,
  type WikiSummary,
  type Wiki,
  type WikiPage,
  type WikiPageNode,
  type WikiPageType,
  type Note,
  type GeneratedOutput,
} from '@/api/studio'
import { renderMarkdown, renderNoteMarkdown, formatRelative } from '@/utils/markdown'

const route = useRoute()
const router = useRouter()

const DOC_TYPE = { value: 'doc' as WikiPageType, label: '文档', hint: '直接写 Markdown', icon: Document as Component }
const pageTypes: { value: WikiPageType; label: string; hint: string; icon: Component }[] = [
  DOC_TYPE,
  { value: 'note', label: '引用笔记', hint: '随笔记同步更新', icon: Notebook },
  { value: 'output', label: '引用产出', hint: '来自输出中心', icon: Files },
  { value: 'link', label: '外部链接', hint: '收藏一个网址', icon: Link },
]
const typeMeta = (t?: string) => pageTypes.find((p) => p.value === t) ?? DOC_TYPE

// ---------- 空间 ----------
const wikis = ref<WikiSummary[]>([])
const loading = ref(false)
const wiki = computed(() => {
  const id = Number(route.params.id)
  return id ? wikis.value.find((w) => w.id === id) || null : null
})

async function loadWikis() {
  loading.value = true
  try {
    wikis.value = (await wikiApi.list()) || []
  } catch {
    wikis.value = []
  } finally {
    loading.value = false
  }
}

const wikiEditorOpen = ref(false)
const savingWiki = ref(false)
const wikiForm = reactive<Wiki>({ name: '' })
const wikiTags = ref<string[]>([])

function openWikiEditor(w?: WikiSummary) {
  Object.assign(wikiForm, { id: w?.id, name: w?.name || '', description: w?.description || '' })
  wikiTags.value = w?.tags ? [...w.tags] : []
  wikiEditorOpen.value = true
}

async function saveWiki() {
  savingWiki.value = true
  try {
    const payload: Wiki = {
      name: wikiForm.name,
      description: wikiForm.description,
      tags: JSON.stringify(wikiTags.value),
    }
    if (wikiForm.id) {
      await wikiApi.update(wikiForm.id, payload)
      await loadWikis()
    } else {
      const created = await wikiApi.create(payload)
      await loadWikis()
      router.push(`/wiki/${created.id}`)
    }
    wikiEditorOpen.value = false
    ElMessage.success('已保存')
  } finally {
    savingWiki.value = false
  }
}

async function removeWiki() {
  if (!wikiForm.id) return
  await ElMessageBox.confirm(`删除空间「${wikiForm.name}」及其全部页面？被引用的笔记和产出不会删除。`, '删除空间', {
    type: 'warning',
  })
  await wikiApi.remove(wikiForm.id)
  wikiEditorOpen.value = false
  ElMessage.success('已删除')
  await loadWikis()
  router.push('/wiki')
}

// ---------- 页面树 ----------
const tree = ref<WikiPageNode[]>([])
const treeRef = ref<{ setCurrentKey: (k: number | null) => void }>()

async function loadTree() {
  if (!wiki.value) return
  try {
    tree.value = (await wikiApi.tree(wiki.value.id)) || []
  } catch {
    tree.value = []
  }
}

interface TreeNodeLike {
  level: number
  data: unknown
  parent: TreeNodeLike | null
  childNodes: TreeNodeLike[]
}

const nodeId = (n: TreeNodeLike) => (n.data as WikiPageNode).id

async function onDrop(dragging: TreeNodeLike, drop: TreeNodeLike, type: 'before' | 'after' | 'inner') {
  if (!wiki.value) return
  const parent = type === 'inner' ? drop : drop.parent
  if (!parent) return
  const parentId = parent.level === 0 ? 0 : nodeId(parent)
  const position = parent.childNodes.findIndex((n) => nodeId(n) === nodeId(dragging))
  try {
    await wikiApi.movePage(wiki.value.id, nodeId(dragging), parentId, position < 0 ? undefined : position)
  } finally {
    await loadTree()
  }
}

function findNode(nodes: WikiPageNode[], id: number): WikiPageNode | null {
  for (const n of nodes) {
    if (n.id === id) return n
    const hit = findNode(n.children || [], id)
    if (hit) return hit
  }
  return null
}

// ---------- 页面 ----------
const page = ref<WikiPage | null>(null)
const pageLoading = ref(false)
const editing = ref(false)
const savingPage = ref(false)
const pageDraft = reactive({ title: '', content: '' })

let openSeq = 0
async function openPage(id: number) {
  if (!wiki.value) return
  const seq = ++openSeq
  pageLoading.value = true
  editing.value = false
  try {
    const loaded = await wikiApi.page(wiki.value.id, id)
    if (seq !== openSeq) return
    page.value = loaded
    treeRef.value?.setCurrentKey(id)
  } catch {
    if (seq === openSeq) page.value = null
  } finally {
    if (seq === openSeq) pageLoading.value = false
  }
}

/** 引用笔记里的 [[双链]] 可直接跳到对应笔记 */
const noteIndex = ref<{ id: number; title: string }[]>([])
const noteTitleSet = computed(() => new Set(noteIndex.value.map((n) => n.title)))
watch(
  () => page.value?.pageType,
  async (t) => {
    if (t === 'note' && !noteIndex.value.length) {
      const res = await noteApi.list({ size: 100 }).catch(() => null)
      noteIndex.value = (res?.records || []).map((n) => ({ id: n.id!, title: n.title }))
    }
  }
)

function onBodyClick(e: MouseEvent) {
  const a = (e.target as HTMLElement).closest('a[data-note]') as HTMLAnchorElement | null
  if (!a) return
  e.preventDefault()
  const hit = noteIndex.value.find((n) => n.title === a.dataset.note)
  router.push(hit ? `/notes/${hit.id}` : '/notes')
}

function startEdit() {
  if (!page.value) return
  pageDraft.title = page.value.title || ''
  pageDraft.content = page.value.content || ''
  editing.value = true
}

async function savePage() {
  if (!wiki.value || !page.value?.id) return
  savingPage.value = true
  try {
    const saved = await wikiApi.updatePage(wiki.value.id, page.value.id, {
      title: pageDraft.title,
      content: pageDraft.content,
      pageType: page.value.pageType,
      refId: page.value.refId,
    })
    page.value = { ...page.value, ...saved, content: pageDraft.content }
    editing.value = false
    ElMessage.success('已保存')
    await loadTree()
  } finally {
    savingPage.value = false
  }
}

async function removePage() {
  if (!wiki.value || !page.value?.id) return
  const node = findNode(tree.value, page.value.id)
  const extra = node?.children?.length ? '及其全部子页面' : ''
  await ElMessageBox.confirm(`删除页面「${page.value.title}」${extra}？`, '删除页面', { type: 'warning' })
  const res = await wikiApi.removePage(wiki.value.id, page.value.id)
  ElMessage.success(`已删除 ${res?.deleted ?? 1} 个页面`)
  page.value = null
  await Promise.all([loadTree(), loadWikis()])
}

// ---------- 新建页面 ----------
const creatorOpen = ref(false)
const creatingPage = ref(false)
const refLoading = ref(false)
const newPage = reactive<WikiPage>({ pageType: 'doc', title: '', content: '', parentId: 0 })
const noteOptions = ref<Note[]>([])
const outputOptions = ref<GeneratedOutput[]>([])
const isRefType = computed(() => newPage.pageType === 'note' || newPage.pageType === 'output')
const parentTitle = computed(() => (newPage.parentId ? findNode(tree.value, newPage.parentId)?.title : ''))
const canCreatePage = computed(() => {
  if (isRefType.value) return !!newPage.refId
  if (!newPage.title?.trim()) return false
  return newPage.pageType !== 'link' || /^https?:\/\//.test(newPage.content || '')
})

function openPageCreator(parentId: number) {
  Object.assign(newPage, { pageType: 'doc', title: '', content: '', parentId, refId: undefined })
  creatorOpen.value = true
}

async function setNewType(t: WikiPageType) {
  newPage.pageType = t
  newPage.refId = undefined
  if (t === 'note' && !noteOptions.value.length) {
    refLoading.value = true
    noteOptions.value = (await noteApi.list({ size: 100 }).catch(() => null))?.records || []
    refLoading.value = false
  } else if (t === 'output' && !outputOptions.value.length) {
    refLoading.value = true
    outputOptions.value = (await outputApi.list({ size: 100 }).catch(() => null))?.records || []
    refLoading.value = false
  }
}

async function createPage() {
  if (!wiki.value) return
  creatingPage.value = true
  try {
    const created = await wikiApi.createPage(wiki.value.id, {
      parentId: newPage.parentId,
      pageType: newPage.pageType,
      title: newPage.title?.trim() || undefined,
      content: newPage.pageType === 'link' ? newPage.content?.trim() : isRefType.value ? undefined : '',
      refId: newPage.refId,
    })
    creatorOpen.value = false
    await Promise.all([loadTree(), loadWikis()])
    await openPage(created.id!)
    if (created.pageType === 'doc') startEdit()
  } finally {
    creatingPage.value = false
  }
}

watch(
  () => route.params.id,
  async () => {
    page.value = null
    tree.value = []
    if (!wikis.value.length) await loadWikis()
    await loadTree()
    if (tree.value[0]) await openPage(tree.value[0].id)
  }
)

onMounted(async () => {
  await loadWikis()
  if (wiki.value) {
    await loadTree()
    if (tree.value[0]) await openPage(tree.value[0].id)
  } else if (route.params.id) {
    router.replace('/wiki')
  }
})
</script>

<style scoped>
.wiki-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(280px, 1fr));
  gap: 14px;
  min-height: 200px;
}

.span-all {
  grid-column: 1 / -1;
}

.wiki-card {
  display: flex;
  flex-direction: column;
  padding: 20px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  cursor: pointer;
  transition:
    transform var(--dur-base) var(--ease-spring),
    box-shadow var(--dur-base);
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.wiki-card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
}

.wiki-icon {
  width: 40px;
  height: 40px;
  display: grid;
  place-items: center;
  margin-bottom: 14px;
  border-radius: 12px;
  background: var(--solid-bg);
  color: var(--solid-fg);
  font-size: 17px;
  font-weight: 650;
}

.wiki-card h3 {
  margin: 0 0 6px;
  font-size: 16px;
  font-weight: 600;
  color: var(--text-primary);
}

.wiki-card p {
  flex: 1;
  margin: 0 0 12px;
  font-size: 13px;
  line-height: 1.55;
  color: var(--text-secondary);
}

.wiki-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-bottom: 12px;
}

.layout {
  display: grid;
  grid-template-columns: 300px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}

.tree-panel {
  position: sticky;
  top: 0;
  max-height: calc(100vh - 200px);
  overflow-y: auto;
}

.page-tree {
  background: transparent;
  --el-tree-node-hover-bg-color: var(--bg-hover);
}

.page-tree :deep(.el-tree-node__content) {
  height: 34px;
  border-radius: var(--radius-sm);
}

.page-tree :deep(.el-tree-node.is-current > .el-tree-node__content) {
  background: var(--accent-soft);
}

.tree-node {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13.5px;
  color: var(--text-primary);
}

.type-icon {
  color: var(--text-tertiary);
  flex-shrink: 0;
}

.tree-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.tree-actions {
  opacity: 0;
  transition: opacity var(--dur-fast);
}

.tree-node:hover .tree-actions {
  opacity: 1;
}

.fg-icon-btn.mini {
  width: 22px;
  height: 22px;
}

.page-panel {
  min-height: 560px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.page-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  gap: 16px;
}

.page-title {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 8px;
}

.page-title h2 {
  margin: 0;
  font-size: 22px;
  font-weight: 650;
  letter-spacing: -0.02em;
  color: var(--text-primary);
}

.title-input {
  width: 100%;
  border: 0;
  border-bottom: 1px solid var(--hairline);
  outline: none;
  background: transparent;
  padding: 2px 0 6px;
  font-size: 22px;
  font-weight: 650;
  color: var(--text-primary);
}

.page-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.wiki-body :deep(a.wikilink) {
  padding: 0 2px;
  border-radius: 4px;
  background: var(--accent-soft);
  color: var(--accent);
  text-decoration: none;
}

.wiki-body :deep(a.wikilink.missing) {
  background: transparent;
  color: var(--text-tertiary);
  text-decoration: underline dashed;
}

.wiki-body {
  padding-top: 6px;
}

.md-input {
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
}

.md-input:focus {
  border-color: var(--accent);
}

.link-card {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 16px 18px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  color: var(--accent);
  text-decoration: none;
  word-break: break-all;
}

.link-card:hover {
  border-color: var(--accent);
}

.type-picker {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
}

.type-picker button {
  display: grid;
  grid-template-columns: auto 1fr;
  grid-template-rows: auto auto;
  column-gap: 10px;
  align-items: center;
  padding: 10px 12px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  text-align: left;
  cursor: pointer;
}

.type-picker button .el-icon {
  grid-row: span 2;
  font-size: 18px;
  color: var(--text-tertiary);
}

.type-picker button strong {
  font-size: 13px;
  color: var(--text-primary);
}

.type-picker button small {
  font-size: 11.5px;
  color: var(--text-tertiary);
}

.type-picker button.on {
  border-color: var(--accent);
  background: var(--accent-soft);
}

.type-picker button.on .el-icon {
  color: var(--accent);
}

.hint {
  margin: 0;
  font-size: 12px;
  color: var(--text-tertiary);
}

.full {
  width: 100%;
}

.left {
  float: left;
}

.tall {
  flex: 1;
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .tree-panel {
    position: static;
  }
}
</style>
