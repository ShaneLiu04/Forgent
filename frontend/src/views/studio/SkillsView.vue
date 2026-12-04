<template>
  <div class="page-container">
    <PageHeader
      eyebrow="Studio · Skills"
      title="Skills 市场"
      subtitle="可复用的提示词能力包：内置开箱即用，Fork 后自由改造，并可绑定到 Agent。"
    >
      <el-input
        v-model="keyword"
        :prefix-icon="Search"
        placeholder="搜索名称或描述"
        clearable
        class="search"
        @input="debouncedLoad"
      />
      <el-button type="primary" :icon="Plus" @click="openEditor()">新建 Skill</el-button>
    </PageHeader>

    <div class="toolbar">
      <div class="seg">
        <button v-for="s in scopes" :key="s.value" :class="{ on: scope === s.value }" @click="setScope(s.value)">
          {{ s.label }}
        </button>
      </div>
      <div class="chips">
        <button
          v-for="c in categories"
          :key="c.value"
          class="fg-chip"
          :class="{ 'is-active': category === c.value }"
          @click="setCategory(c.value)"
        >
          {{ c.label }}
        </button>
      </div>
    </div>

    <div v-loading="loading" class="grid">
      <article
        v-for="(s, i) in skills"
        :key="s.id"
        class="card"
        :style="{ animationDelay: `${Math.min(i, 12) * 30}ms` }"
      >
        <div class="card-top">
          <span class="cat-icon" :data-cat="s.category">
            <el-icon><component :is="categoryMeta(s.category).icon" /></el-icon>
          </span>
          <span v-if="s.builtin === 1" class="pill-tag">内置</span>
          <span v-else-if="s.status !== 'ACTIVE'" class="pill-tag muted">已停用</span>
          <span v-else class="pill-tag mine">我的</span>
        </div>
        <h3>{{ s.name }}</h3>
        <p class="desc">{{ s.description || '暂无描述' }}</p>
        <footer>
          <span class="fg-meta">{{ categoryMeta(s.category).label }}</span>
          <div class="actions">
            <el-tooltip v-if="s.builtin === 1" content="Fork 到我的 Skills" placement="top">
              <button class="fg-icon-btn ghost" @click="fork(s)">
                <el-icon><CopyDocument /></el-icon>
              </button>
            </el-tooltip>
            <template v-else>
              <el-tooltip content="编辑" placement="top">
                <button class="fg-icon-btn ghost" @click="openEditor(s)">
                  <el-icon><EditPen /></el-icon>
                </button>
              </el-tooltip>
              <el-tooltip content="删除" placement="top">
                <button class="fg-icon-btn ghost danger" @click="remove(s)">
                  <el-icon><Delete /></el-icon>
                </button>
              </el-tooltip>
            </template>
            <el-button size="small" type="primary" :disabled="s.status !== 'ACTIVE'" @click="openRunner(s)"
              >运行</el-button
            >
          </div>
        </footer>
      </article>

      <div v-if="!loading && !skills.length" class="fg-empty span-all">
        <el-icon><Suitcase /></el-icon>
        <h4>{{ scope === 'mine' ? '还没有自己的 Skill' : '没有匹配的 Skill' }}</h4>
        <p>从内置 Skill Fork 一份，或直接新建。</p>
      </div>
    </div>

    <!-- 运行 -->
    <el-drawer v-model="runnerOpen" :title="running?.name" size="640px" destroy-on-close>
      <template v-if="running">
        <p class="drawer-desc">{{ running.description }}</p>
        <el-form label-position="top">
          <el-form-item label="输入">
            <el-input
              v-model="runInput"
              type="textarea"
              :rows="8"
              maxlength="20000"
              show-word-limit
              placeholder="粘贴需要处理的内容"
            />
            <el-button
              v-if="running.exampleInput"
              link
              type="primary"
              class="example-btn"
              @click="runInput = running.exampleInput || ''"
            >
              填入示例
            </el-button>
          </el-form-item>
          <el-form-item label="检索知识库（可选）">
            <KbSelect v-model="runKbIds" />
            <p class="hint">Skill 自带的参考知识库会自动合并；检索不到内容时只基于输入作答。</p>
          </el-form-item>
        </el-form>
        <el-button type="primary" :icon="VideoPlay" :loading="runLoading" :disabled="!runInput.trim()" @click="run"
          >运行</el-button
        >
        <RunResult
          v-if="runResult"
          class="result"
          :result="runResult"
          :title="running.name"
          source-type="skill"
          :source-id="running.id"
        />
      </template>
    </el-drawer>

    <!-- 新建 / 编辑 -->
    <el-dialog v-model="editorOpen" :title="form.id ? '编辑 Skill' : '新建 Skill'" width="680px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <div class="row">
          <el-form-item label="名称" prop="name" class="grow">
            <el-input v-model="form.name" maxlength="100" placeholder="例如：论文精读" />
          </el-form-item>
          <el-form-item label="分类">
            <el-select v-model="form.category" style="width: 140px">
              <el-option v-for="c in categories.slice(1)" :key="c.value" :label="c.label" :value="c.value" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="描述">
          <el-input v-model="form.description" maxlength="500" placeholder="一句话说明它解决什么问题" />
        </el-form-item>
        <el-form-item label="提示词模板" prop="promptTemplate">
          <el-input
            v-model="form.promptTemplate"
            type="textarea"
            :rows="8"
            placeholder="用 {{input}} 表示用户输入；不写占位符则输入会追加在模板末尾"
          />
        </el-form-item>
        <div class="row">
          <el-form-item label="示例输入" class="grow">
            <el-input v-model="form.exampleInput" type="textarea" :rows="3" />
          </el-form-item>
          <el-form-item label="示例输出" class="grow">
            <el-input v-model="form.exampleOutput" type="textarea" :rows="3" />
          </el-form-item>
        </div>
        <el-form-item label="参考知识库">
          <KbSelect v-model="formKbIds" placeholder="运行时自动在这些知识库中检索" />
        </el-form-item>
        <el-form-item label="启用">
          <el-switch v-model="formActive" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editorOpen = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted, type Component } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  Search,
  Plus,
  CopyDocument,
  EditPen,
  Delete,
  VideoPlay,
  Suitcase,
  Reading,
  DocumentChecked,
  Cpu,
  Document,
  MagicStick,
} from '@element-plus/icons-vue'
import PageHeader from '@/components/shell/PageHeader.vue'
import KbSelect from '@/components/studio/KbSelect.vue'
import RunResult from '@/components/studio/RunResult.vue'
import { skillApi, parseIds, type Skill, type StudioRunResult } from '@/api/studio'

const scopes = [
  { value: 'all', label: '全部' },
  { value: 'builtin', label: '内置' },
  { value: 'mine', label: '我的' },
] as const

const categories = [
  { value: '', label: '全部分类' },
  { value: 'reading', label: '阅读理解' },
  { value: 'review', label: '审查' },
  { value: 'coding', label: '编程' },
  { value: 'writing', label: '写作' },
  { value: 'custom', label: '自定义' },
]

const CUSTOM_META = { label: '自定义', icon: MagicStick as Component }
const CATEGORY_META: Record<string, { label: string; icon: Component }> = {
  reading: { label: '阅读理解', icon: Reading },
  review: { label: '审查', icon: DocumentChecked },
  coding: { label: '编程', icon: Cpu },
  writing: { label: '写作', icon: Document },
  custom: CUSTOM_META,
}
const categoryMeta = (c?: string) => CATEGORY_META[c || 'custom'] ?? CUSTOM_META

const skills = ref<Skill[]>([])
const loading = ref(false)
const scope = ref<'all' | 'builtin' | 'mine'>('all')
const category = ref('')
const keyword = ref('')

async function load() {
  loading.value = true
  try {
    const res = await skillApi.list({
      scope: scope.value,
      category: category.value || undefined,
      keyword: keyword.value || undefined,
      size: 60,
    })
    skills.value = res.records || []
  } catch {
    skills.value = []
  } finally {
    loading.value = false
  }
}

let timer: ReturnType<typeof setTimeout> | undefined
function debouncedLoad() {
  clearTimeout(timer)
  timer = setTimeout(load, 300)
}

function setScope(v: 'all' | 'builtin' | 'mine') {
  scope.value = v
  load()
}

function setCategory(v: string) {
  category.value = v
  load()
}

async function fork(s: Skill) {
  const copy = await skillApi.fork(s.id!)
  ElMessage.success(`已 Fork 为「${copy.name}」`)
  scope.value = 'mine'
  await load()
}

async function remove(s: Skill) {
  await ElMessageBox.confirm(`删除「${s.name}」？已绑定它的 Agent 会同时解绑。`, '删除 Skill', { type: 'warning' })
  await skillApi.remove(s.id!)
  ElMessage.success('已删除')
  await load()
}

// ---------- 运行 ----------
const runnerOpen = ref(false)
const running = ref<Skill | null>(null)
const runInput = ref('')
const runKbIds = ref<number[]>([])
const runLoading = ref(false)
const runResult = ref<StudioRunResult | null>(null)

function openRunner(s: Skill) {
  running.value = s
  runInput.value = ''
  runKbIds.value = []
  runResult.value = null
  runnerOpen.value = true
}

async function run() {
  if (!running.value) return
  runLoading.value = true
  try {
    runResult.value = await skillApi.run(running.value.id!, runInput.value, runKbIds.value)
  } finally {
    runLoading.value = false
  }
}

// ---------- 编辑 ----------
const editorOpen = ref(false)
const saving = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<Skill>({ name: '', category: 'custom' })
const formKbIds = ref<number[]>([])
const formActive = ref(true)
const rules: FormRules = {
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }],
  promptTemplate: [{ required: true, message: '请输入提示词模板', trigger: 'blur' }],
}

function openEditor(s?: Skill) {
  Object.keys(form).forEach((k) => delete (form as Record<string, unknown>)[k])
  Object.assign(form, s ? { ...s } : { name: '', category: 'custom', promptTemplate: '' })
  formKbIds.value = parseIds(s?.referenceDocs)
  formActive.value = !s || s.status === 'ACTIVE'
  editorOpen.value = true
}

async function save() {
  if (!(await formRef.value?.validate().catch(() => false))) return
  saving.value = true
  try {
    const payload: Skill = {
      ...form,
      referenceDocs: formKbIds.value.length ? JSON.stringify(formKbIds.value) : '',
      status: formActive.value ? 'ACTIVE' : 'DISABLED',
    }
    if (form.id) await skillApi.update(form.id, payload)
    else await skillApi.create(payload)
    ElMessage.success('已保存')
    editorOpen.value = false
    if (!form.id) scope.value = 'mine'
    await load()
  } finally {
    saving.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.search {
  width: 240px;
}

.toolbar {
  display: flex;
  align-items: center;
  gap: 16px;
  flex-wrap: wrap;
  margin-bottom: 18px;
}

.seg {
  display: inline-flex;
  padding: 3px;
  border-radius: var(--radius-pill);
  background: var(--bg-raised);
  border: 1px solid var(--hairline);
}

.seg button {
  height: 28px;
  padding: 0 14px;
  border: 0;
  border-radius: var(--radius-pill);
  background: transparent;
  color: var(--text-secondary);
  font-size: 13px;
  cursor: pointer;
  transition: all var(--dur-fast) var(--ease-spring);
}

.seg button.on {
  background: var(--bg-elevated);
  color: var(--text-primary);
  box-shadow: var(--shadow-sm);
  font-weight: 600;
}

.chips {
  display: flex;
  gap: 6px;
  flex-wrap: wrap;
}

.grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(260px, 1fr));
  gap: 14px;
  min-height: 200px;
}

.span-all {
  grid-column: 1 / -1;
}

.card {
  display: flex;
  flex-direction: column;
  padding: 18px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-lg);
  background: var(--bg-raised);
  transition:
    transform var(--dur-base) var(--ease-spring),
    box-shadow var(--dur-base);
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.card:hover {
  transform: translateY(-2px);
  box-shadow: var(--shadow-md);
}

.card-top {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 14px;
}

.cat-icon {
  width: 36px;
  height: 36px;
  display: grid;
  place-items: center;
  border-radius: 10px;
  font-size: 18px;
  color: var(--accent);
  background: var(--accent-soft);
}

.cat-icon[data-cat='review'] {
  color: var(--warning);
  background: var(--warning-soft);
}

.cat-icon[data-cat='coding'] {
  color: var(--info);
  background: var(--info-soft);
}

.cat-icon[data-cat='writing'] {
  color: var(--success);
  background: var(--success-soft);
}

.pill-tag.mine {
  color: var(--accent);
}

.pill-tag.muted {
  color: var(--text-tertiary);
}

.card h3 {
  margin: 0 0 6px;
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.desc {
  flex: 1;
  margin: 0 0 14px;
  font-size: 13px;
  line-height: 1.55;
  color: var(--text-secondary);
  display: -webkit-box;
  -webkit-line-clamp: 3;
  line-clamp: 3;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

.card footer {
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.actions {
  display: flex;
  align-items: center;
  gap: 4px;
}

.drawer-desc {
  margin: 0 0 16px;
  color: var(--text-secondary);
  font-size: 13px;
}

.example-btn {
  margin-top: 4px;
}

.hint {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--text-tertiary);
}

.result {
  margin-top: 18px;
}

.row {
  display: flex;
  gap: 12px;
}

.grow {
  flex: 1;
}
</style>
