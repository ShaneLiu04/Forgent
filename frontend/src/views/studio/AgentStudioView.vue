<template>
  <div class="page-container studio">
    <PageHeader
      eyebrow="Studio · Agents"
      title="Agent Studio"
      subtitle="组合系统提示、Skills 与知识库，打造你自己的专属助手，并立即对话验证。"
    >
      <el-button type="primary" :icon="Plus" @click="startCreate">新建 Agent</el-button>
    </PageHeader>

    <div class="layout">
      <aside class="fg-panel list">
        <el-input
          v-model="keyword"
          :prefix-icon="Search"
          placeholder="搜索"
          clearable
          size="small"
          class="list-search"
        />
        <div v-loading="loading" class="list-body">
          <button
            v-for="a in filtered"
            :key="a.id"
            class="agent-item"
            :class="{ on: current?.id === a.id }"
            @click="select(a)"
          >
            <span class="avatar">{{ a.name.slice(0, 1) }}</span>
            <span class="meta">
              <strong>{{ a.name }}</strong>
              <small>{{ a.description || styleLabel(a.outputStyle) }}</small>
            </span>
            <span class="status-dot" :class="a.status === 'ACTIVE' ? '' : 'idle'" />
          </button>
          <div v-if="!loading && !agents.length" class="fg-empty">
            <el-icon><MagicStick /></el-icon>
            <h4>还没有 Agent</h4>
            <el-button size="small" @click="startCreate">创建第一个</el-button>
          </div>
        </div>
      </aside>

      <section v-if="current" class="fg-panel main">
        <div class="main-head">
          <div>
            <h2>{{ current.id ? current.name : '新建 Agent' }}</h2>
            <p v-if="current.agentKey" class="fg-meta">{{ current.agentKey }}</p>
          </div>
          <div class="seg">
            <button :class="{ on: tab === 'config' }" @click="tab = 'config'">配置</button>
            <button :class="{ on: tab === 'chat' }" :disabled="!current.id" @click="tab = 'chat'">测试对话</button>
          </div>
        </div>

        <!-- 配置 -->
        <el-form
          v-show="tab === 'config'"
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="config"
        >
          <div class="row">
            <el-form-item label="名称" prop="name" class="grow">
              <el-input v-model="form.name" maxlength="100" placeholder="例如：Java 面试官" />
            </el-form-item>
            <el-form-item label="启用">
              <el-switch v-model="formActive" />
            </el-form-item>
          </div>
          <el-form-item label="描述">
            <el-input v-model="form.description" maxlength="500" placeholder="一句话说明它的用途" />
          </el-form-item>
          <el-form-item label="系统提示" prop="systemPrompt">
            <el-input
              v-model="form.systemPrompt"
              type="textarea"
              :rows="7"
              placeholder="定义角色、目标、语气与边界，例如：你是一名严格但友善的 Java 面试官……"
            />
          </el-form-item>
          <div class="row">
            <el-form-item label="输出风格" class="grow">
              <div class="seg">
                <button
                  v-for="s in styles"
                  :key="s.value"
                  type="button"
                  :class="{ on: form.outputStyle === s.value }"
                  @click="form.outputStyle = s.value"
                >
                  {{ s.label }}
                </button>
              </div>
            </el-form-item>
            <el-form-item :label="`温度 · ${(form.temperature ?? 0.7).toFixed(1)}`" class="grow">
              <el-slider v-model="temperature" :min="0" :max="2" :step="0.1" :show-tooltip="false" />
            </el-form-item>
          </div>
          <el-form-item label="知识库">
            <KbSelect v-model="kbIds" placeholder="对话时检索这些知识库；不选则不检索" />
          </el-form-item>
          <el-form-item label="Skills">
            <el-select
              v-model="skillIds"
              multiple
              filterable
              collapse-tags
              collapse-tags-tooltip
              placeholder="选择要绑定的 Skills"
              class="full"
            >
              <el-option v-for="s in skillOptions" :key="s.id" :label="s.name" :value="s.id!">
                <span>{{ s.name }}</span>
                <span class="opt-tag">{{ s.builtin === 1 ? '内置' : '我的' }}</span>
              </el-option>
            </el-select>
            <p class="hint">绑定的 Skill 会作为能力说明注入系统提示，Agent 会在合适的时候按 Skill 的方式工作。</p>
          </el-form-item>
          <div class="form-actions">
            <el-button v-if="current.id" type="danger" plain :icon="Delete" @click="remove">删除</el-button>
            <span class="spacer" />
            <el-button type="primary" :loading="saving" @click="save">{{ current.id ? '保存' : '创建' }}</el-button>
          </div>
        </el-form>

        <!-- 测试对话 -->
        <div v-show="tab === 'chat'" class="chat">
          <div ref="scrollRef" class="messages">
            <div v-if="!messages.length" class="fg-empty">
              <el-icon><ChatDotRound /></el-icon>
              <h4>和「{{ current.name }}」聊聊</h4>
              <p>对话只用于测试，不会进入问答历史；最近 12 轮会作为上下文。</p>
            </div>
            <div v-for="(m, i) in messages" :key="i" class="msg" :class="m.role">
              <div v-if="m.role === 'user'" class="bubble">{{ m.content }}</div>
              <div v-else class="bubble md-body" v-html="renderMarkdown(m.content)" />
              <div v-if="m.result?.sources?.length" class="msg-sources">
                <span v-for="s in m.result.sources" :key="s.index" class="pill-tag"
                  >[{{ s.index }}] {{ s.sourceName }}</span
                >
              </div>
              <div v-if="m.result" class="fg-meta msg-meta">{{ (m.result.latencyMs / 1000).toFixed(1) }}s</div>
            </div>
            <div v-if="sending" class="msg assistant">
              <div class="bubble typing"><span /><span /><span /></div>
            </div>
          </div>
          <div class="composer">
            <el-input
              v-model="draft"
              type="textarea"
              :autosize="{ minRows: 1, maxRows: 5 }"
              resize="none"
              placeholder="输入消息，Enter 发送，Shift+Enter 换行"
              @keydown.enter.exact.prevent="send"
            />
            <button class="fg-icon-btn ghost" title="清空对话" @click="messages = []">
              <el-icon><Delete /></el-icon>
            </button>
            <el-button type="primary" :icon="Promotion" :loading="sending" :disabled="!draft.trim()" @click="send" />
          </div>
        </div>
      </section>

      <section v-else class="fg-panel main">
        <div class="fg-empty tall">
          <el-icon><MagicStick /></el-icon>
          <h4>选择左侧的 Agent，或新建一个</h4>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { ref, reactive, computed, onMounted, nextTick } from 'vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { Plus, Search, Delete, MagicStick, ChatDotRound, Promotion } from '@element-plus/icons-vue'
import PageHeader from '@/components/shell/PageHeader.vue'
import KbSelect from '@/components/studio/KbSelect.vue'
import {
  agentApi,
  skillApi,
  parseIds,
  type CustomAgent,
  type Skill,
  type StudioRunResult,
  type ChatTurn,
} from '@/api/studio'
import { renderMarkdown } from '@/utils/markdown'

const styles = [
  { value: 'concise', label: '简洁' },
  { value: 'detailed', label: '详细' },
  { value: 'structured', label: '结构化' },
]
const styleLabel = (v?: string) => styles.find((s) => s.value === v)?.label || '默认风格'

const agents = ref<CustomAgent[]>([])
const loading = ref(false)
const keyword = ref('')
const filtered = computed(() => {
  const k = keyword.value.trim().toLowerCase()
  return k ? agents.value.filter((a) => `${a.name} ${a.description || ''}`.toLowerCase().includes(k)) : agents.value
})

const current = ref<CustomAgent | null>(null)
const tab = ref<'config' | 'chat'>('config')
const skillOptions = ref<Skill[]>([])

async function loadAgents() {
  loading.value = true
  try {
    agents.value = (await agentApi.list('', 1, 100)).records || []
  } catch {
    agents.value = []
  } finally {
    loading.value = false
  }
}

async function loadSkills() {
  try {
    const res = await skillApi.list({ scope: 'all', size: 100 })
    skillOptions.value = (res.records || []).filter((s) => s.status === 'ACTIVE')
  } catch {
    skillOptions.value = []
  }
}

// ---------- 配置表单 ----------
const formRef = ref<FormInstance>()
const form = reactive<CustomAgent>({ name: '' })
const formActive = ref(true)
const kbIds = ref<number[]>([])
const skillIds = ref<number[]>([])
const saving = ref(false)
const temperature = computed({
  get: () => form.temperature ?? 0.7,
  set: (v: number) => (form.temperature = v),
})
const rules: FormRules = {
  name: [{ required: true, message: '请输入名称', trigger: 'blur' }],
  systemPrompt: [{ required: true, message: '请填写系统提示', trigger: 'blur' }],
}

function fillForm(a: CustomAgent) {
  Object.keys(form).forEach((k) => delete (form as Record<string, unknown>)[k])
  Object.assign(form, { outputStyle: 'detailed', temperature: 0.7, ...a })
  if (form.temperature != null) form.temperature = Number(form.temperature)
  formActive.value = a.status !== 'DISABLED'
  kbIds.value = parseIds(a.kbIds)
}

async function select(a: CustomAgent) {
  current.value = a
  fillForm(a)
  messages.value = []
  tab.value = 'config'
  skillIds.value = []
  if (a.id) {
    try {
      skillIds.value = (await agentApi.skills(a.id)).map((s) => s.id!)
    } catch {
      skillIds.value = []
    }
  }
}

function startCreate() {
  select({ name: '', systemPrompt: '', outputStyle: 'detailed', temperature: 0.7, status: 'ACTIVE' })
}

async function save() {
  if (!(await formRef.value?.validate().catch(() => false))) return
  saving.value = true
  try {
    const payload: CustomAgent = {
      ...form,
      kbIds: kbIds.value.length ? JSON.stringify(kbIds.value) : '',
      status: formActive.value ? 'ACTIVE' : 'DISABLED',
    }
    const saved = form.id ? await agentApi.update(form.id, payload) : await agentApi.create(payload)
    await agentApi.bindSkills(saved.id!, skillIds.value)
    ElMessage.success(form.id ? '已保存' : '已创建，可以开始测试对话')
    await loadAgents()
    const fresh = agents.value.find((a) => a.id === saved.id) || saved
    current.value = fresh
    fillForm(fresh)
    if (!payload.id) tab.value = 'chat'
  } finally {
    saving.value = false
  }
}

async function remove() {
  if (!current.value?.id) return
  await ElMessageBox.confirm(`删除「${current.value.name}」？`, '删除 Agent', { type: 'warning' })
  await agentApi.remove(current.value.id)
  ElMessage.success('已删除')
  current.value = null
  await loadAgents()
}

// ---------- 测试对话 ----------
interface Msg extends ChatTurn {
  result?: StudioRunResult
}
const messages = ref<Msg[]>([])
const draft = ref('')
const sending = ref(false)
const scrollRef = ref<HTMLElement>()

function scrollDown() {
  nextTick(() => scrollRef.value?.scrollTo({ top: scrollRef.value.scrollHeight, behavior: 'smooth' }))
}

async function send() {
  const text = draft.value.trim()
  if (!text || sending.value || !current.value?.id) return
  if (current.value.status === 'DISABLED') {
    ElMessage.warning('Agent 已停用，请先在配置中启用')
    return
  }
  const history: ChatTurn[] = messages.value.map(({ role, content }) => ({ role, content }))
  messages.value.push({ role: 'user', content: text })
  draft.value = ''
  sending.value = true
  scrollDown()
  try {
    const result = await agentApi.chat(current.value.id, text, history)
    messages.value.push({ role: 'assistant', content: result.output, result })
  } catch {
    messages.value.pop()
    draft.value = text
  } finally {
    sending.value = false
    scrollDown()
  }
}

onMounted(async () => {
  await Promise.all([loadAgents(), loadSkills()])
  const first = agents.value[0]
  if (first) await select(first)
})
</script>

<style scoped>
.layout {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 14px;
  align-items: start;
}

.list {
  padding: 12px;
  position: sticky;
  top: 0;
}

.list-search {
  margin-bottom: 8px;
}

.list-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-height: 120px;
  max-height: calc(100vh - 260px);
  overflow-y: auto;
}

.agent-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px;
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  text-align: left;
  cursor: pointer;
  transition: background-color var(--dur-fast);
}

.agent-item:hover {
  background: var(--bg-hover);
}

.agent-item.on {
  background: var(--accent-soft);
}

.avatar {
  width: 34px;
  height: 34px;
  flex-shrink: 0;
  display: grid;
  place-items: center;
  border-radius: 10px;
  background: var(--solid-bg);
  color: var(--solid-fg);
  font-weight: 650;
}

.meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.meta strong {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.meta small {
  font-size: 12px;
  color: var(--text-tertiary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.main {
  min-height: 560px;
  display: flex;
  flex-direction: column;
}

.main-head {
  display: flex;
  justify-content: space-between;
  align-items: flex-start;
  margin-bottom: 18px;
}

.main-head h2 {
  margin: 0;
  font-size: 18px;
  font-weight: 650;
  color: var(--text-primary);
}

.seg {
  display: inline-flex;
  padding: 3px;
  border-radius: var(--radius-pill);
  background: var(--bg-surface);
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
}

.seg button:disabled {
  opacity: 0.4;
  cursor: not-allowed;
}

.seg button.on {
  background: var(--bg-elevated);
  color: var(--text-primary);
  box-shadow: var(--shadow-sm);
  font-weight: 600;
}

.row {
  display: flex;
  gap: 16px;
}

.grow {
  flex: 1;
}

.full {
  width: 100%;
}

.opt-tag {
  float: right;
  font-size: 12px;
  color: var(--text-tertiary);
}

.hint {
  margin: 4px 0 0;
  font-size: 12px;
  color: var(--text-tertiary);
}

.form-actions {
  display: flex;
  align-items: center;
  padding-top: 8px;
}

.spacer {
  flex: 1;
}

.chat {
  flex: 1;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.messages {
  flex: 1;
  min-height: 360px;
  max-height: calc(100vh - 340px);
  overflow-y: auto;
  display: flex;
  flex-direction: column;
  gap: 14px;
  padding: 4px 2px 12px;
}

.msg {
  display: flex;
  flex-direction: column;
  max-width: 82%;
}

.msg.user {
  align-self: flex-end;
  align-items: flex-end;
}

.bubble {
  padding: 10px 14px;
  border-radius: 16px;
  font-size: 14px;
  line-height: 1.6;
  white-space: pre-wrap;
}

.msg.user .bubble {
  background: var(--solid-bg);
  color: var(--solid-fg);
  border-bottom-right-radius: 6px;
}

.msg.assistant .bubble {
  white-space: normal;
  background: var(--bg-surface);
  border: 1px solid var(--hairline);
  border-bottom-left-radius: 6px;
}

.msg-sources {
  display: flex;
  flex-wrap: wrap;
  gap: 4px;
  margin-top: 6px;
}

.msg-meta {
  margin-top: 4px;
}

.typing {
  display: flex;
  gap: 4px;
  padding: 14px;
}

.typing span {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--text-tertiary);
  animation: blink 1.2s infinite ease-in-out;
}

.typing span:nth-child(2) {
  animation-delay: 0.15s;
}

.typing span:nth-child(3) {
  animation-delay: 0.3s;
}

@keyframes blink {
  0%,
  80%,
  100% {
    opacity: 0.25;
  }
  40% {
    opacity: 1;
  }
}

.composer {
  display: flex;
  align-items: flex-end;
  gap: 8px;
  padding-top: 12px;
  border-top: 1px solid var(--hairline);
}

.tall {
  flex: 1;
}

@media (max-width: 900px) {
  .layout {
    grid-template-columns: 1fr;
  }

  .list {
    position: static;
  }
}
</style>
