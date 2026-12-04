<template>
  <div class="chat">
    <!-- ===== 会话栏 ===== -->
    <aside class="threads">
      <button class="new-thread" @click="newConversation">
        <el-icon size="15"><EditPen /></el-icon>
        <span>新建对话</span>
      </button>

      <div class="thread-search">
        <el-icon size="13"><Search /></el-icon>
        <input v-model="threadFilter" placeholder="搜索对话" />
      </div>

      <div v-loading="convLoading" class="thread-list">
        <template v-for="group in groupedConversations" :key="group.label">
          <div class="eyebrow thread-group">{{ group.label }}</div>
          <div
            v-for="conv in group.items"
            :key="conv.id"
            class="thread"
            :class="{ active: currentConvId === conv.id }"
            @click="switchConversation(conv.id)"
          >
            <span class="thread-title">{{ conv.title || '新对话' }}</span>
            <button class="thread-del" title="删除" @click.stop="deleteConversation(conv.id)">
              <el-icon size="12"><Delete /></el-icon>
            </button>
          </div>
        </template>
        <div v-if="!convLoading && !filteredConversations.length" class="thread-empty">
          {{ threadFilter ? '没有匹配的对话' : '还没有对话' }}
        </div>
      </div>
    </aside>

    <!-- ===== 主区域 ===== -->
    <section class="stage">
      <div ref="messagesAreaRef" class="scroller">
        <!-- 欢迎页 -->
        <div v-if="showWelcome" class="welcome">
          <ForgentLogo :size="56" />
          <h1 class="welcome-title">今天想从知识库里弄清楚什么？</h1>
          <p class="welcome-sub">混合检索 · 交叉重排 · 自纠错生成。每一句回答都能追溯到原文切片。</p>
          <div class="suggestions">
            <button v-for="q in quickQuestions" :key="q.text" class="suggestion" @click="sendMessage(q.text)">
              <el-icon size="15"><component :is="q.icon" /></el-icon>
              <span class="suggestion-text">{{ q.text }}</span>
              <span class="suggestion-hint">{{ q.hint }}</span>
            </button>
          </div>
        </div>

        <!-- 消息流 -->
        <div v-else class="column">
          <template v-for="msg in messages" :key="msg.id || msg.tempId">
            <div v-if="msg.role === 'user'" class="turn user">
              <div class="user-bubble">{{ msg.content }}</div>
            </div>

            <div v-else class="turn assistant">
              <div class="assistant-head">
                <ForgentLogo :size="22" />
                <span class="assistant-name">Forgent</span>
                <span v-if="msg.isStreaming" class="live-dot" />
              </div>

              <!-- 推理步骤 -->
              <div v-if="msg.agentSteps?.length" class="steps" :class="{ open: msg.showSteps || msg.isStreaming }">
                <button class="steps-toggle" @click="msg.showSteps = !msg.showSteps">
                  <el-icon size="13" :class="{ spinning: msg.isStreaming && !msg.content }">
                    <Loading v-if="msg.isStreaming && !msg.content" />
                    <Finished v-else />
                  </el-icon>
                  <span>{{ stepSummary(msg) }}</span>
                  <el-icon size="11" class="chev"><ArrowDown /></el-icon>
                </button>
                <ol v-if="msg.showSteps || msg.isStreaming" class="step-list">
                  <li v-for="(s, i) in msg.agentSteps" :key="i" class="step">
                    <span class="step-kind mono">{{ stepLabel[s.type] || s.type }}</span>
                    <span class="step-text">{{ s.text }}</span>
                  </li>
                </ol>
              </div>

              <!-- 正文 -->
              <div class="answer md-body" :data-msg-id="msg.id || msg.tempId">
                <div v-if="msg.isStreaming && !msg.content && !msg.agentSteps?.length" class="thinking">
                  <span /><span /><span />
                </div>
                <div v-else :class="{ live: msg.isStreaming }" v-html="msg.renderedHtml" />
              </div>

              <!-- 引用来源 -->
              <div v-if="msg.sources?.length" class="cites">
                <button
                  v-for="(src, i) in msg.sources"
                  :id="`source-${msg.id || msg.tempId}-${i}`"
                  :key="i"
                  class="cite"
                  :class="{ active: msg.activeSource === i }"
                  @click="msg.activeSource = msg.activeSource === i ? null : i"
                >
                  <span class="cite-idx mono">{{ src.index ?? Number(i) + 1 }}</span>
                  <span class="cite-name">{{ src.name }}</span>
                  <span v-if="src.score" class="cite-score mono">{{ (src.score * 100).toFixed(0) }}%</span>
                </button>
              </div>
              <transition name="fade">
                <div v-if="msg.activeSource != null && msg.sources?.[msg.activeSource]" class="cite-preview">
                  <div class="cite-preview-meta">
                    <el-icon size="13"><Document /></el-icon>
                    <span>{{ msg.sources[msg.activeSource].name }}</span>
                    <span v-if="msg.sources[msg.activeSource].chapter" class="muted">
                      · {{ msg.sources[msg.activeSource].chapter }}
                    </span>
                    <span v-if="msg.sources[msg.activeSource].pageNumber" class="muted">
                      · 第 {{ msg.sources[msg.activeSource].pageNumber }} 页
                    </span>
                  </div>
                  <p class="cite-preview-text">{{ msg.sources[msg.activeSource].content }}</p>
                </div>
              </transition>

              <!-- 句子级溯源 -->
              <div v-if="msg.provenance?.length" class="provenance">
                <button class="steps-toggle" @click="msg.showProvenance = !msg.showProvenance">
                  <el-icon size="13"><CollectionTag /></el-icon>
                  <span>句子级溯源 · {{ msg.provenance.length }} 句已对齐原文</span>
                  <el-icon size="11" class="chev" :class="{ up: msg.showProvenance }"><ArrowDown /></el-icon>
                </button>
                <transition name="fade">
                  <div v-if="msg.showProvenance" class="prov-list">
                    <div
                      v-for="(item, idx) in msg.provenance"
                      :key="idx"
                      class="prov"
                      @click="scrollSentenceIntoView(item.sentence)"
                    >
                      <p class="prov-sentence">{{ item.sentence }}</p>
                      <div class="prov-refs">
                        <span
                          v-for="(r, ridx) in item.references.slice(0, 3)"
                          :key="ridx"
                          class="pill-tag"
                          :title="r.snippet"
                          @click.stop="scrollToSource(msg, r.chunkId)"
                        >
                          {{ r.documentName || '来源' }}
                          <span class="mono muted">{{ Math.round(r.score * 100) }}%</span>
                        </span>
                      </div>
                    </div>
                  </div>
                </transition>
              </div>

              <!-- 操作 -->
              <div v-if="!msg.isStreaming" class="actions">
                <button class="act" title="复制" @click="copyContent(msg.content)">
                  <el-icon size="14"><CopyDocument /></el-icon>
                </button>
                <button class="act" :class="{ on: msg.feedback === 1 }" title="有帮助" @click="submitFeedback(msg, 1)">
                  <el-icon size="14"><CircleCheck /></el-icon>
                </button>
                <button
                  class="act"
                  :class="{ off: msg.feedback === -1 }"
                  title="没帮助"
                  @click="submitFeedback(msg, -1)"
                >
                  <el-icon size="14"><Warning /></el-icon>
                </button>
                <button class="act" title="存为笔记" @click="saveAsNote(msg)">
                  <el-icon size="14"><Notebook /></el-icon>
                </button>
                <button v-if="msg.retrievalLog" class="act text" @click="showRetrievalLog(msg)">
                  <el-icon size="14"><DataAnalysis /></el-icon>
                  <span>检索过程</span>
                </button>
              </div>
            </div>
          </template>
        </div>
      </div>

      <!-- ===== 输入卡片 ===== -->
      <div class="composer-wrap">
        <div class="composer" :class="{ busy: isStreaming }">
          <textarea
            ref="inputRef"
            v-model="inputText"
            rows="1"
            :placeholder="isStreaming ? '正在生成…' : '向知识库提问，Enter 发送，Shift + Enter 换行'"
            :disabled="isStreaming"
            @input="autoGrow"
            @keydown.enter.exact.prevent="handleSend"
          />
          <div class="composer-bar">
            <el-dropdown trigger="click" :hide-on-click="false" placement="top-start">
              <button class="scope">
                <el-icon size="13"><Collection /></el-icon>
                <span>{{ scopeLabel }}</span>
                <el-icon size="10"><ArrowDown /></el-icon>
              </button>
              <template #dropdown>
                <el-dropdown-menu class="scope-menu">
                  <div class="scope-head eyebrow">检索范围</div>
                  <el-dropdown-item v-for="kb in knowledgeBases" :key="kb.id" @click="toggleKb(kb.id)">
                    <el-checkbox :model-value="selectedKbIds.includes(kb.id)" @click.prevent />
                    <span class="scope-name">{{ kb.name }}</span>
                  </el-dropdown-item>
                  <el-dropdown-item v-if="selectedKbIds.length" divided @click="selectedKbIds = []">
                    恢复全库检索
                  </el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
            <span class="composer-hint">混合检索 · 重排 · 自纠错</span>
            <button class="send" :disabled="!inputText.trim() || isStreaming" title="发送" @click="handleSend">
              <el-icon v-if="!isStreaming" size="16"><ArrowUp /></el-icon>
              <span v-else class="stop" />
            </button>
          </div>
        </div>
        <p class="composer-foot">回答由检索到的文档生成，请以原文为准</p>
      </div>
    </section>

    <!-- ===== 检索过程 ===== -->
    <el-dialog v-model="retrievalLogVisible" title="检索过程" width="620px">
      <div v-if="currentRetrievalLog" class="rl">
        <div class="rl-pipe">
          <template v-for="(step, i) in pipelineSteps" :key="step">
            <span class="rl-node">{{ step }}</span>
            <span v-if="i < pipelineSteps.length - 1" class="rl-arrow" />
          </template>
        </div>

        <div class="rl-block">
          <div class="eyebrow">Query 改写</div>
          <div class="rl-query">
            <div>
              <span class="rl-label">原始</span>
              <p>{{ currentRetrievalLog.originalQuery || '-' }}</p>
            </div>
            <div class="improved">
              <span class="rl-label">改写后</span>
              <p>{{ currentRetrievalLog.rewrittenQuery || '-' }}</p>
            </div>
          </div>
        </div>

        <div class="rl-block">
          <div class="eyebrow">多路召回与融合</div>
          <div class="rl-metrics">
            <div>
              <b class="mono">{{ currentRetrievalLog.vectorResults ?? 0 }}</b
              ><span>向量召回</span>
            </div>
            <div>
              <b class="mono">{{ currentRetrievalLog.bm25Results ?? 0 }}</b
              ><span>BM25 召回</span>
            </div>
            <div>
              <b class="mono">{{ currentRetrievalLog.rrfCount ?? 0 }}</b
              ><span>RRF 融合</span>
            </div>
            <div>
              <b class="mono">{{ currentRetrievalLog.rerankTop ?? 5 }}</b
              ><span>注入上下文</span>
            </div>
          </div>
        </div>

        <div class="rl-status" :class="currentRetrievalLog.isFallback ? 'warn' : 'ok'">
          <el-icon size="15"><Warning v-if="currentRetrievalLog.isFallback" /><CircleCheck v-else /></el-icon>
          {{ currentRetrievalLog.isFallback ? '低置信度，走兜底响应' : '检索命中，正常生成' }}
        </div>
      </div>
      <div v-else class="muted">暂无检索日志</div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { notifySaved } from '@/utils/notify'
import { ref, reactive, onMounted, nextTick, computed, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ArrowDown,
  ArrowUp,
  CircleCheck,
  Collection,
  CollectionTag,
  CopyDocument,
  DataAnalysis,
  Delete,
  Document,
  EditPen,
  Finished,
  Loading,
  Search,
  Warning,
  Reading,
  Lock,
  Cpu,
  Histogram,
  Notebook,
} from '@element-plus/icons-vue'
import { marked } from 'marked'
import DOMPurify from 'dompurify'
import { chatApi, type Conversation, type Message } from '@/api/chat'
import { knowledgeApi } from '@/api/knowledge'
import { noteApi } from '@/api/studio'
import { toNoteTitle } from '@/utils/markdown'
import ForgentLogo from '@/components/brand/ForgentLogo.vue'

marked.setOptions({ breaks: true, gfm: true })

const route = useRoute()

// ── 状态 ──
const conversations = ref<Conversation[]>([])
const convLoading = ref(false)
const threadFilter = ref('')
const currentConvId = ref<number | null>(null)
const messages = ref<any[]>([])
const messagesAreaRef = ref<HTMLElement>()
const inputRef = ref<HTMLTextAreaElement>()
const inputText = ref('')
const isStreaming = ref(false)
const knowledgeBases = ref<{ id: number; name: string }[]>([])
const selectedKbIds = ref<number[]>([])
const retrievalLogVisible = ref(false)
const currentRetrievalLog = ref<any>(null)
let scrollScheduled = false

const showWelcome = computed(() => !currentConvId.value && messages.value.length === 0)

const quickQuestions = [
  { icon: Reading, text: 'RAG 检索链路如何保证答案可追溯？', hint: '架构' },
  { icon: Lock, text: '令牌吊销与改密后旧会话如何失效？', hint: '安全' },
  { icon: Cpu, text: 'Craft 引擎如何拆解多步骤任务？', hint: 'Agent' },
  { icon: Histogram, text: '总结知识库中关于评测指标的约定', hint: '评测' },
]

const pipelineSteps = ['Query 改写', '向量 + BM25', 'RRF 融合', 'Cross 重排', '生成 + 自纠错']

const stepLabel: Record<string, string> = {
  intent: '意图',
  rewrite: '改写',
  retrieval: '召回',
  rerank: '重排',
  reflection: '自检',
}

const stepSummary = (msg: any) => {
  if (msg.isStreaming && !msg.content) return `正在推理 · ${msg.agentSteps.length} 步`
  return `已完成 ${msg.agentSteps.length} 步推理`
}

const filteredConversations = computed(() => {
  const k = threadFilter.value.trim()
  return k ? conversations.value.filter((c) => (c.title || '').includes(k)) : conversations.value
})

const groupedConversations = computed(() => {
  const today: Conversation[] = []
  const week: Conversation[] = []
  const older: Conversation[] = []
  const now = Date.now()
  for (const c of filteredConversations.value) {
    const t = new Date((c as any).updateTime || (c as any).createTime || 0).getTime()
    const diff = (now - t) / 86400000
    if (diff < 1) today.push(c)
    else if (diff < 7) week.push(c)
    else older.push(c)
  }
  return [
    { label: '今天', items: today },
    { label: '近 7 天', items: week },
    { label: '更早', items: older },
  ].filter((g) => g.items.length)
})

const scopeLabel = computed(() => {
  if (!selectedKbIds.value.length) return '全部知识库'
  if (selectedKbIds.value.length === 1) {
    return knowledgeBases.value.find((k) => k.id === selectedKbIds.value[0])?.name || '1 个知识库'
  }
  return `${selectedKbIds.value.length} 个知识库`
})

const toggleKb = (id: number) => {
  const i = selectedKbIds.value.indexOf(id)
  if (i >= 0) selectedKbIds.value.splice(i, 1)
  else selectedKbIds.value.push(id)
}

// ── 生命周期 ──
onMounted(async () => {
  await Promise.all([loadConversations(), loadKnowledgeBases()])
  const idParam = route.params['id']
  if (idParam) switchConversation(Number(idParam))
  const preset = route.query['q']
  if (typeof preset === 'string' && preset.trim()) {
    inputText.value = preset.slice(0, 2000)
    nextTick(() => inputRef.value?.focus())
  }
})

watch(
  () => route.query['new'],
  (v) => {
    if (v) newConversation()
  }
)

// ── 知识库 ──
const loadKnowledgeBases = async () => {
  try {
    const res = await knowledgeApi.list({ size: 50, status: 'ready' })
    knowledgeBases.value = (res.records || []).map((kb: any) => ({ id: kb.id, name: kb.name }))
  } catch {
    /* 知识库列表不可用时退化为全库检索 */
  }
}

// ── 会话 ──
const loadConversations = async () => {
  convLoading.value = true
  try {
    const res = await chatApi.listConversations({ size: 50 })
    conversations.value = res.records || []
  } finally {
    convLoading.value = false
  }
}

const parseMaybe = (v: unknown) => (v ? (typeof v === 'string' ? JSON.parse(v) : v) : null)

const switchConversation = async (convId: number) => {
  currentConvId.value = convId
  const res = await chatApi.getHistory(convId, { size: 100 })
  messages.value = (res.records || []).map((m: Message) => ({
    ...m,
    sources: parseMaybe(m.sources),
    provenance: parseMaybe(m.provenance),
    retrievalLog: parseMaybe(m.retrievalLog),
    renderedHtml: m.role === 'assistant' ? renderMd(m.content) : '',
    activeSource: null,
    showProvenance: false,
    showSteps: false,
    isStreaming: false,
  }))
  await scrollToBottom()
}

const newConversation = () => {
  currentConvId.value = null
  messages.value = []
  inputText.value = ''
  nextTick(() => inputRef.value?.focus())
}

const deleteConversation = async (convId: number) => {
  await ElMessageBox.confirm('删除后无法恢复，确认删除该对话？', '删除对话', {
    type: 'warning',
    confirmButtonText: '删除',
    cancelButtonText: '取消',
  })
  await chatApi.deleteConversation(convId)
  if (currentConvId.value === convId) newConversation()
  await loadConversations()
  ElMessage.success('已删除')
}

// ── 发送 ──
const autoGrow = () => {
  const el = inputRef.value
  if (!el) return
  el.style.height = 'auto'
  el.style.height = `${Math.min(el.scrollHeight, 200)}px`
}

const handleSend = () => sendMessage(inputText.value)

const sendMessage = async (text: string) => {
  const content = text.trim()
  if (!content || isStreaming.value) return

  inputText.value = ''
  nextTick(autoGrow)
  isStreaming.value = true

  messages.value.push({ tempId: Date.now(), role: 'user', content, isStreaming: false })

  const aiMsg = reactive({
    tempId: Date.now() + 1,
    role: 'assistant',
    content: '',
    renderedHtml: '',
    sources: null as any,
    provenance: null as any,
    activeSource: null as number | null,
    showProvenance: false,
    agentSteps: [] as { type: string; text: string }[],
    showSteps: false,
    isStreaming: true,
    feedback: 0,
    retrievalLog: null as any,
  })
  messages.value.push(aiMsg)
  await scrollToBottom()

  let pendingTokenBuffer = ''
  let flushTimer: number | null = null

  const flushPendingTokens = () => {
    if (!pendingTokenBuffer) return
    aiMsg.content += pendingTokenBuffer
    aiMsg.renderedHtml = renderMd(aiMsg.content)
    pendingTokenBuffer = ''
    scheduleScrollToBottom()
  }

  const scheduleTokenFlush = () => {
    if (flushTimer !== null) return
    flushTimer = window.setTimeout(() => {
      flushTimer = null
      flushPendingTokens()
    }, 40)
  }

  const stopFlush = () => {
    if (flushTimer !== null) {
      window.clearTimeout(flushTimer)
      flushTimer = null
    }
    flushPendingTokens()
  }

  // SSE 依赖 HttpOnly Cookie 中的 access_token 认证
  const params = new URLSearchParams({ message: content })
  if (currentConvId.value) params.append('conversationId', String(currentConvId.value))
  if (selectedKbIds.value.length) params.append('kbIds', selectedKbIds.value.join(','))

  const sse = new EventSource(`/api/v2/chat/stream?${params.toString()}`, { withCredentials: true })

  sse.addEventListener('token', (e) => {
    const d = JSON.parse(e.data)
    pendingTokenBuffer += d.content ?? ''
    scheduleTokenFlush()
  })

  const agentEvents = ['intent', 'rewrite', 'retrieval', 'rerank', 'reflection']
  agentEvents.forEach((evt) => {
    sse.addEventListener(evt, (e) => {
      const d = JSON.parse(e.data)
      let text = ''
      if (evt === 'intent') text = `${d.intentType} · 置信度 ${(d.confidence * 100).toFixed(0)}%`
      else if (evt === 'rewrite') text = d.fromCache ? '命中改写缓存' : d.rewritten
      else if (evt === 'retrieval') text = `向量 + BM25 共召回 ${d.totalCount} 个切片`
      else if (evt === 'rerank') text = `交叉重排取 Top-${d.topK}，压缩为 ${d.compressed} 段上下文`
      else if (evt === 'reflection')
        text = `第 ${d.round} 轮${d.passed ? '通过' : '未通过'} · 置信度 ${(d.confidence * 100).toFixed(0)}%`
      aiMsg.agentSteps.push({ type: evt, text })
      scheduleScrollToBottom()
    })
  })

  sse.addEventListener('done', (e) => {
    const d = JSON.parse(e.data)
    stopFlush()
    aiMsg.sources = d.sources || null
    aiMsg.provenance = d.provenance || null
    aiMsg.retrievalLog = d.retrievalLog || null
    aiMsg.renderedHtml = renderMd(aiMsg.content)
    aiMsg.isStreaming = false
    isStreaming.value = false
    if (d.conversationId) currentConvId.value = d.conversationId
    sse.close()
    loadConversations()
    scheduleScrollToBottom()
  })

  sse.onerror = () => {
    stopFlush()
    aiMsg.content = aiMsg.content || '生成失败，请重试。'
    aiMsg.renderedHtml = renderMd(aiMsg.content)
    aiMsg.isStreaming = false
    isStreaming.value = false
    sse.close()
  }
}

// ── 工具 ──
const renderMd = (content: string) => (content ? DOMPurify.sanitize(marked.parse(content) as string) : '')

const scrollToBottom = async () => {
  await nextTick()
  const el = messagesAreaRef.value
  if (el) el.scrollTop = el.scrollHeight
}

const scheduleScrollToBottom = () => {
  if (scrollScheduled) return
  scrollScheduled = true
  requestAnimationFrame(async () => {
    await scrollToBottom()
    scrollScheduled = false
  })
}

const copyContent = async (content: string) => {
  await navigator.clipboard.writeText(content)
  ElMessage.success('已复制')
}

const saveAsNote = async (msg: any) => {
  const idx = messages.value.indexOf(msg)
  const question = messages.value
    .slice(0, idx)
    .reverse()
    .find((m) => m.role === 'user')?.content as string | undefined
  const title = toNoteTitle(question, '问答记录')
  const refs = Array.isArray(msg.sources)
    ? msg.sources
        .map((s: any, i: number) => `- [${i + 1}] ${s.sourceName || s.fileName || s.title || '未命名文档'}`)
        .join('\n')
    : ''
  const content = [question ? `> ${question}` : '', msg.content, refs ? `---\n**引用来源**\n\n${refs}` : '']
    .filter(Boolean)
    .join('\n\n')
  const note = await noteApi.create({ title, content, tags: JSON.stringify(['问答']) })
  notifySaved('已存为笔记', `/notes/${note.id}`)
}

const submitFeedback = async (msg: any, rating: number) => {
  if (!msg.id) return
  await chatApi.submitFeedback(msg.id, rating)
  msg.feedback = rating
  ElMessage.success(rating === 1 ? '感谢反馈' : '已记录，我们会改进')
}

const showRetrievalLog = (msg: any) => {
  currentRetrievalLog.value = msg.retrievalLog
  retrievalLogVisible.value = true
}

const scrollSentenceIntoView = (sentence: string) => {
  if ('find' in window) (window as any).find(sentence, false, false, true)
}

const scrollToSource = (msg: any, chunkId: string) => {
  if (!msg.sources || !chunkId) return
  const index = msg.sources.findIndex((s: any) => s.chunkId === chunkId)
  if (index < 0) return
  msg.activeSource = index
  document
    .getElementById(`source-${msg.id || msg.tempId}-${index}`)
    ?.scrollIntoView({ behavior: 'smooth', block: 'center' })
}
</script>

<style scoped>
.chat {
  display: flex;
  height: 100%;
  min-height: 0;
}

/* ── 会话栏 ── */
.threads {
  width: 248px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding: 14px 10px;
  border-right: 1px solid var(--hairline);
}

.new-thread {
  height: 36px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 12px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-sm);
  background: var(--bg-raised);
  color: var(--text-primary);
  font: inherit;
  font-size: 13.5px;
  font-weight: 550;
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease-out);
}

.new-thread:hover {
  background: var(--bg-hover);
}

.thread-search {
  height: 32px;
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 0 10px;
  border-radius: var(--radius-sm);
  background: var(--bg-inset);
  color: var(--text-tertiary);
}

.thread-search input {
  flex: 1;
  min-width: 0;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--text-primary);
  font: inherit;
  font-size: 13px;
}

.thread-list {
  flex: 1;
  overflow-y: auto;
  margin: 0 -4px;
  padding: 0 4px;
}

.thread-group {
  padding: 12px 8px 6px;
}

.thread {
  height: 34px;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 0 4px 0 10px;
  border-radius: var(--radius-sm);
  color: var(--text-secondary);
  font-size: 13.5px;
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease-out);
}

.thread:hover {
  background: var(--bg-hover);
}

.thread.active {
  background: var(--bg-raised);
  color: var(--text-primary);
  box-shadow: inset 0 0 0 1px var(--hairline);
}

.thread-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.thread-del {
  width: 24px;
  height: 24px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 6px;
  background: transparent;
  color: var(--text-tertiary);
  opacity: 0;
  cursor: pointer;
}

.thread:hover .thread-del {
  opacity: 1;
}

.thread-del:hover {
  background: var(--danger-soft);
  color: var(--danger);
}

.thread-empty {
  padding: 24px 8px;
  color: var(--text-tertiary);
  font-size: 13px;
  text-align: center;
}

/* ── 主区 ── */
.stage {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.scroller {
  flex: 1;
  overflow-y: auto;
  padding: 0 24px;
}

.welcome {
  max-width: 720px;
  min-height: 100%;
  margin: 0 auto;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  padding: 48px 0 24px;
  text-align: center;
  animation: liquid-fade-in-up var(--dur-slow) var(--ease-spring) both;
}

.welcome-title {
  margin: 22px 0 8px;
  font-size: 30px;
  font-weight: 650;
  letter-spacing: -0.025em;
  color: var(--text-primary);
}

.welcome-sub {
  margin: 0 0 32px;
  color: var(--text-secondary);
  font-size: 15px;
}

.suggestions {
  width: 100%;
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.suggestion {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 14px 16px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-md);
  background: var(--bg-raised);
  color: var(--text-secondary);
  font: inherit;
  font-size: 13.5px;
  text-align: left;
  cursor: pointer;
  transition:
    transform var(--dur-fast) var(--ease-spring),
    border-color var(--dur-fast) var(--ease-out),
    background var(--dur-fast) var(--ease-out);
}

.suggestion:hover {
  transform: translateY(-1px);
  border-color: var(--hairline-strong);
  background: var(--bg-elevated);
  color: var(--text-primary);
}

.suggestion-text {
  flex: 1;
}

.suggestion-hint {
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-tertiary);
}

.column {
  max-width: 760px;
  margin: 0 auto;
  padding: 32px 0 24px;
  display: flex;
  flex-direction: column;
  gap: 28px;
}

.turn {
  animation: liquid-fade-in-up var(--dur-base) var(--ease-spring) both;
}

.turn.user {
  display: flex;
  justify-content: flex-end;
}

.user-bubble {
  max-width: 78%;
  padding: 10px 16px;
  border-radius: 18px 18px 6px 18px;
  background: var(--bg-elevated);
  border: 1px solid var(--hairline);
  color: var(--text-primary);
  font-size: 15px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-word;
}

.assistant-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 10px;
}

.assistant-name {
  font-size: 13.5px;
  font-weight: 600;
  color: var(--text-primary);
}

.live-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--accent);
  animation: status-pulse 1.4s ease-in-out infinite;
}

/* 推理步骤 */
.steps,
.provenance {
  margin-bottom: 12px;
}

.steps-toggle {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 5px 10px 5px 8px;
  border: 1px solid var(--hairline);
  border-radius: 999px;
  background: transparent;
  color: var(--text-secondary);
  font: inherit;
  font-size: 12.5px;
  cursor: pointer;
  transition: background var(--dur-fast) var(--ease-out);
}

.steps-toggle:hover {
  background: var(--bg-hover);
}

.chev {
  transition: transform var(--dur-fast) var(--ease-out);
}

.steps.open .chev,
.chev.up {
  transform: rotate(180deg);
}

.spinning {
  animation: rotate 1s linear infinite;
}

.step-list {
  margin: 10px 0 0 12px;
  padding: 2px 0 2px 16px;
  border-left: 1px solid var(--hairline);
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.step {
  display: flex;
  align-items: baseline;
  gap: 10px;
  font-size: 13px;
  animation: liquid-fade-in-up var(--dur-base) var(--ease-spring) both;
}

.step-kind {
  flex-shrink: 0;
  width: 34px;
  color: var(--accent);
  font-size: 11.5px;
}

.step-text {
  color: var(--text-secondary);
}

/* 正文 */
.answer {
  font-size: 15px;
  line-height: 1.75;
  color: var(--text-primary);
}

.thinking {
  display: inline-flex;
  gap: 4px;
}

.thinking span {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--text-tertiary);
  animation: typing-bounce 1.2s ease-in-out infinite;
}

.thinking span:nth-child(2) {
  animation-delay: 0.15s;
}

.thinking span:nth-child(3) {
  animation-delay: 0.3s;
}

/* 引用 */
.cites {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 14px;
}

.cite {
  max-width: 260px;
  height: 28px;
  display: inline-flex;
  align-items: center;
  gap: 7px;
  padding: 0 10px 0 4px;
  border: 1px solid var(--hairline);
  border-radius: 999px;
  background: var(--bg-raised);
  color: var(--text-secondary);
  font: inherit;
  font-size: 12.5px;
  cursor: pointer;
  transition:
    border-color var(--dur-fast) var(--ease-out),
    background var(--dur-fast) var(--ease-out);
}

.cite:hover,
.cite.active {
  border-color: color-mix(in srgb, var(--accent) 50%, transparent);
  background: var(--accent-soft);
  color: var(--text-primary);
}

.cite-idx {
  width: 20px;
  height: 20px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--bg-elevated);
  font-size: 11px;
  color: var(--text-secondary);
}

.cite.active .cite-idx {
  background: var(--accent);
  color: #fff;
}

.cite-name {
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.cite-score {
  font-size: 11px;
  color: var(--text-tertiary);
}

.cite-preview {
  margin-top: 10px;
  padding: 12px 14px;
  border: 1px solid var(--hairline);
  border-left: 2px solid var(--accent);
  border-radius: var(--radius-sm);
  background: var(--bg-raised);
}

.cite-preview-meta {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  color: var(--text-primary);
  font-weight: 550;
}

.cite-preview-text {
  margin: 6px 0 0;
  font-size: 13px;
  line-height: 1.65;
  color: var(--text-secondary);
}

.muted {
  color: var(--text-tertiary);
  font-weight: 400;
}

/* 溯源 */
.provenance {
  margin-top: 14px;
}

.prov-list {
  margin-top: 10px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.prov {
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--bg-inset);
  cursor: pointer;
}

.prov-sentence {
  margin: 0 0 8px;
  font-size: 13px;
  line-height: 1.6;
  color: var(--text-secondary);
}

.prov-refs {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.prov-refs .pill-tag {
  cursor: pointer;
  gap: 6px;
}

/* 操作 */
.actions {
  display: flex;
  gap: 2px;
  margin-top: 12px;
}

.act {
  height: 28px;
  min-width: 28px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 5px;
  padding: 0 7px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  color: var(--text-tertiary);
  font: inherit;
  font-size: 12.5px;
  cursor: pointer;
  transition:
    background var(--dur-fast) var(--ease-out),
    color var(--dur-fast) var(--ease-out);
}

.act:hover {
  background: var(--bg-hover);
  color: var(--text-primary);
}

.act.on {
  color: var(--success);
}

.act.off {
  color: var(--danger);
}

/* ── 输入卡片 ── */
.composer-wrap {
  padding: 8px 24px 16px;
}

.composer {
  max-width: 760px;
  margin: 0 auto;
  padding: 12px 12px 10px 16px;
  border: 1px solid var(--hairline-strong);
  border-radius: 22px;
  background: var(--bg-raised);
  box-shadow: var(--shadow-md);
  transition:
    border-color var(--dur-fast) var(--ease-out),
    box-shadow var(--dur-fast) var(--ease-out);
}

.composer:focus-within {
  border-color: color-mix(in srgb, var(--accent) 45%, var(--hairline-strong));
  box-shadow:
    var(--shadow-md),
    0 0 0 4px var(--accent-soft);
}

.composer textarea {
  width: 100%;
  min-height: 26px;
  max-height: 200px;
  resize: none;
  border: 0;
  outline: 0;
  background: transparent;
  color: var(--text-primary);
  font: inherit;
  font-size: 15px;
  line-height: 1.6;
}

.composer textarea::placeholder {
  color: var(--text-tertiary);
}

.composer-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
}

.scope {
  height: 28px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 0 10px;
  border: 1px solid var(--hairline);
  border-radius: 999px;
  background: var(--bg-inset);
  color: var(--text-secondary);
  font: inherit;
  font-size: 12.5px;
  cursor: pointer;
}

.scope:hover {
  color: var(--text-primary);
}

.scope-head {
  padding: 6px 12px 4px;
}

.scope-name {
  margin-left: 8px;
}

.composer-hint {
  flex: 1;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--text-quaternary);
}

.send {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border: 0;
  border-radius: 50%;
  background: var(--solid-bg);
  color: var(--solid-fg);
  cursor: pointer;
  transition:
    transform var(--dur-fast) var(--ease-spring),
    opacity var(--dur-fast) var(--ease-out);
}

.send:hover:not(:disabled) {
  transform: scale(1.06);
}

.send:disabled {
  opacity: 0.28;
  cursor: default;
}

.composer.busy .send {
  opacity: 1;
}

.stop {
  width: 11px;
  height: 11px;
  border-radius: 3px;
  background: currentColor;
}

.composer-foot {
  margin: 8px 0 0;
  text-align: center;
  font-size: 11.5px;
  color: var(--text-quaternary);
}

/* ── 检索过程 ── */
.rl {
  display: flex;
  flex-direction: column;
  gap: 20px;
}

.rl-pipe {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.rl-node {
  padding: 4px 10px;
  border: 1px solid var(--hairline);
  border-radius: 999px;
  background: var(--bg-inset);
  font-size: 12px;
  color: var(--text-secondary);
}

.rl-arrow {
  width: 14px;
  height: 1px;
  background: var(--hairline-strong);
}

.rl-block {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.rl-query {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.rl-query > div {
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  background: var(--bg-inset);
}

.rl-query .improved {
  background: var(--accent-soft);
}

.rl-label {
  font-size: 11px;
  color: var(--text-tertiary);
}

.rl-query p {
  margin: 4px 0 0;
  font-size: 13px;
  color: var(--text-primary);
}

.rl-metrics {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
}

.rl-metrics > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 12px;
  border: 1px solid var(--hairline);
  border-radius: var(--radius-sm);
}

.rl-metrics b {
  font-size: 22px;
  font-weight: 600;
  color: var(--text-primary);
}

.rl-metrics span {
  font-size: 12px;
  color: var(--text-tertiary);
}

.rl-status {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  font-size: 13px;
}

.rl-status.ok {
  background: var(--success-soft);
  color: var(--success);
}

.rl-status.warn {
  background: var(--warning-soft);
  color: var(--warning);
}

@media (max-width: 900px) {
  .threads {
    display: none;
  }

  .suggestions {
    grid-template-columns: 1fr;
  }
}
</style>

<style>
/* v-html 内容不带 scoped 属性，光标规则需放在非 scoped 块 */
.chat .answer .live > :last-child:not(ol, ul)::after,
.chat .answer .live > :is(ol, ul):last-child > li:last-child::after {
  content: '';
  display: inline-block;
  width: 7px;
  height: 1.05em;
  margin-left: 2px;
  vertical-align: -0.15em;
  border-radius: 2px;
  background: var(--accent);
  animation: status-pulse 1s steps(2) infinite;
}
</style>
