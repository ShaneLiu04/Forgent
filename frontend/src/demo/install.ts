/**
 * 演示模式：拦截 axios / fetch / EventSource，用本地数据驱动真实 UI。
 * SSE 事件名与载荷严格按后端契约回放（chat: intent/rewrite/retrieval/rerank/token/reflection/done，
 * craft: plan/human_input_required/done），保证演示画面与真实系统一致。
 */
import axios, { type AxiosAdapter, type InternalAxiosRequestConfig } from 'axios'
import request from '@/utils/request'
import * as fx from './fixtures'
import * as ax from './fixtures-admin'
import { studioRoutes } from './fixtures-studio'

type Handler = (ctx: { match: RegExpMatchArray; params: Record<string, any>; body: any }) => unknown

const routes: Array<[string, RegExp, Handler]> = [
  // 用户
  [
    'post',
    /^\/user\/login$/,
    () => ({ token: 'demo', userId: 1, username: 'demo', nickname: fx.demoUser.nickname, avatar: '', role: 'admin' }),
  ],
  ['post', /^\/user\/logout$/, () => null],
  ['get', /^\/user\/info$/, () => fx.demoUser],
  ['get', /^\/user\/list$/, () => ({ records: fx.users, total: fx.users.length, size: 20, current: 1, pages: 1 })],
  [
    'get',
    /^\/user\/login-logs$/,
    () => ({ records: fx.loginLogs, total: fx.loginLogs.length, size: 10, current: 1, pages: 1 }),
  ],

  // 问答
  ['get', /^\/v2\/chat\/conversations$/, () => ({ records: fx.conversations, total: fx.conversations.length })],
  ['get', /^\/v2\/chat\/history\/(\d+)$/, ({ match }) => ({ records: fx.historyFor(Number(match[1])) })],
  ['post', /^\/v2\/chat\/feedback$/, () => null],
  ['delete', /^\/v2\/chat\/conversations\/(\d+)$/, () => null],

  // 知识库
  [
    'get',
    /^\/v2\/kb\/list$/,
    ({ params }) => {
      let records = fx.knowledgeBases
      if (params.status) records = records.filter((k) => k.status === params.status)
      if (params.category) records = records.filter((k) => k.category === params.category)
      if (params.keyword) records = records.filter((k) => k.name.includes(params.keyword))
      return { records, total: records.length, size: params.size || 20, current: 1, pages: 1 }
    },
  ],
  ['get', /^\/v2\/kb\/categories$/, () => [...new Set(fx.knowledgeBases.map((k) => k.category))]],
  ['get', /^\/v2\/kb\/(\d+)\/versions$/, ({ params }) => (params.current ? page(fx.kbVersions) : fx.kbVersions)],
  ['get', /^\/v2\/kb\/(\d+)$/, ({ match }) => fx.knowledgeBases.find((k) => k.id === Number(match[1]))],

  // Craft
  ['get', /^\/craft\/history$/, () => fx.craftHistory],
  [
    'get',
    /^\/craft\/([\w-]+)\/status$/,
    ({ match }) => ({
      craftId: match[1],
      status: 'RUNNING',
      goal: '',
      createTime: new Date().toISOString(),
      completeTime: null,
    }),
  ],
  ['post', /^\/craft\/resume\/([\w-]+)$/, ({ match, body }) => (resumeCraft(match[1]!, body?.response), null)],

  // 统计 / 运维
  ['get', /^\/v2\/stats\/overview$/, () => fx.dashboard],
  ['get', /^\/mcp\/tools$/, () => fx.mcpTools],
  ['get', /^\/admin\/alerts\/recent$/, () => fx.alerts],
  [
    'get',
    /^\/admin\/audit\/messages$/,
    () => ({ records: fx.auditMessages, total: fx.auditMessages.length, size: 20, current: 1, pages: 1 }),
  ],
  ['get', /^\/admin\/rag-eval\/datasets$/, () => ax.ragDatasets],
  ['get', /^\/admin\/rag-eval\/runs$/, () => ax.ragRuns],
  ['get', /^\/admin\/ab-experiments$/, () => ax.experiments],
  ['get', /^\/admin\/ai-config\/list$/, () => ax.aiConfigGrouped],
  ['get', /^\/admin\/ai-config\/models$/, () => ax.chatModels],
  ['get', /^\/admin\/ai-config\/embedding-models$/, () => ax.embeddingModels],

  // Studio
  ...studioRoutes,
]

function page<T>(records: T[]) {
  return { records, total: records.length, size: 10, current: 1, pages: 1 }
}

function resolve(method: string, url: string, params: Record<string, any>, body: any) {
  const path = url.replace(/^\/api/, '').split('?')[0]!
  for (const [m, re, handler] of routes) {
    if (m !== method) continue
    const match = path.match(re)
    if (match) return { found: true, data: handler({ match, params, body }) }
  }
  return { found: false, data: method === 'get' ? [] : null }
}

const demoAdapter: AxiosAdapter = async (config: InternalAxiosRequestConfig) => {
  const method = (config.method || 'get').toLowerCase()
  let body: any = config.data
  if (typeof body === 'string') {
    try {
      body = JSON.parse(body)
    } catch {
      /* 纯文本请求体 */
    }
  }
  await sleep(120 + Math.random() * 180)
  let payload: { code: number; message: string; data: unknown }
  try {
    const { found, data } = resolve(method, config.url || '', config.params || {}, body)
    if (!found) console.info('[demo] 未模拟的接口', method.toUpperCase(), config.url)
    payload = { code: 200, message: 'ok', data }
  } catch (e) {
    payload = { code: 400, message: (e as { demoMessage?: string }).demoMessage || '演示数据处理失败', data: null }
  }
  return { data: payload, status: 200, statusText: 'OK', headers: {}, config }
}

const sleep = (ms: number) => new Promise((r) => setTimeout(r, ms))

// ─────────────────────────── EventSource ───────────────────────────

type Listener = (e: MessageEvent) => void

class DemoEventSource {
  static readonly CONNECTING = 0
  static readonly OPEN = 1
  static readonly CLOSED = 2
  readyState = 0
  url: string
  withCredentials = true
  onopen: ((e: Event) => void) | null = null
  onmessage: Listener | null = null
  onerror: ((e: Event) => void) | null = null
  private listeners = new Map<string, Set<Listener>>()
  private timers: number[] = []

  constructor(url: string | URL) {
    this.url = String(url)
    queueMicrotask(() => this.start())
  }

  addEventListener(type: string, fn: Listener) {
    if (!this.listeners.has(type)) this.listeners.set(type, new Set())
    this.listeners.get(type)!.add(fn)
  }

  removeEventListener(type: string, fn: Listener) {
    this.listeners.get(type)?.delete(fn)
  }

  close() {
    this.readyState = 2
    this.timers.forEach((t) => clearTimeout(t))
    this.timers = []
  }

  emit(type: string, payload: unknown) {
    if (this.readyState === 2) return
    const e = new MessageEvent(type, { data: typeof payload === 'string' ? payload : JSON.stringify(payload) })
    if (type === 'message') this.onmessage?.(e)
    this.listeners.get(type)?.forEach((fn) => fn(e))
  }

  at(ms: number, fn: () => void) {
    this.timers.push(window.setTimeout(fn, ms))
  }

  private start() {
    this.readyState = 1
    this.onopen?.(new Event('open'))
    const u = new URL(this.url, location.origin)
    if (u.pathname.endsWith('/v2/chat/stream')) playChat(this, u.searchParams)
    else if (u.pathname.endsWith('/craft/stream')) playCraft(this, u.searchParams)
    else this.at(300, () => this.emit('done', {}))
  }
}

function playChat(es: DemoEventSource, q: URLSearchParams) {
  const question = q.get('message') || ''
  const answer = fx.answers.find((a) => a.match.test(question))?.answer || fx.fallbackAnswer(question)
  let t = 260
  es.at(t, () => es.emit('intent', { intentType: answer.intent, confidence: 0.94 }))
  es.at((t += 420), () => es.emit('rewrite', { rewritten: answer.rewritten, fromCache: false }))
  es.at((t += 520), () => es.emit('retrieval', { totalCount: 27 }))
  es.at((t += 380), () => es.emit('rerank', { topK: 5, compressed: answer.sources.length }))

  const tokens = answer.content.match(/[\s\S]{1,3}/g) || []
  t += 260
  tokens.forEach((piece, i) => es.at(t + i * 22, () => es.emit('token', { content: piece })))
  t += tokens.length * 22 + 160
  es.at(t, () => es.emit('reflection', { round: 1, passed: true, confidence: 0.91 }))
  es.at((t += 240), () =>
    es.emit('done', {
      conversationId: Number(q.get('conversationId')) || fx.conversations[0]!.id,
      sources: answer.sources,
      provenance: fx.provenanceFor(answer),
      retrievalLog: {
        originalQuery: question,
        rewrittenQuery: answer.rewritten,
        vectorResults: 20,
        bm25Results: 20,
        rrfCount: 27,
        rerankTop: 5,
        isFallback: false,
      },
    })
  )
}

const pendingCrafts = new Map<string, { es: DemoEventSource; goal: string; started: number }>()

function playCraft(es: DemoEventSource, q: URLSearchParams) {
  const goal = q.get('goal') || ''
  const craftId = `cf-${Math.random().toString(16).slice(2, 6)}`
  const started = Date.now()
  const steps = fx.craftPlan(goal)
  const collaborative = /确认|先给我看|帮我确认/.test(goal)

  es.at(700, () => {
    if (collaborative) {
      es.emit('human_input_required', { craftId, question: '请确认计划是否可行？', plan: steps })
      pendingCrafts.set(craftId, { es, goal, started })
    } else {
      es.emit('plan', { craftId, goal, mode: 'COMPLEX', steps, estimatedBudget: { tokens: 24000, timeMs: 60000 } })
      finishCraft(es, craftId, goal, started, 5200)
    }
  })
}

function finishCraft(es: DemoEventSource, craftId: string, goal: string, started: number, delay: number) {
  es.at(delay, () =>
    es.emit('done', {
      craftId,
      output: fx.craftOutput(goal),
      trace: fx.craftTrace,
      elapsedMs: Date.now() - started,
    })
  )
}

function resumeCraft(craftId: string, response?: string) {
  const pending = pendingCrafts.get(craftId)
  if (!pending) return
  pendingCrafts.delete(craftId)
  const { es, goal, started } = pending
  es.at(400, () => {
    es.emit('plan', {
      craftId,
      goal,
      mode: 'COLLABORATIVE',
      steps: fx.craftPlan(goal),
      estimatedBudget: { tokens: 24000, timeMs: 60000 },
    })
  })
  finishCraft(es, craftId, goal, started, 4600)
  console.info('[demo] 人工确认：', response)
}

// ─────────────────────────── fetch ───────────────────────────

function installFetch() {
  const original = window.fetch.bind(window)
  window.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
    const url = typeof input === 'string' ? input : input instanceof URL ? input.href : input.url
    const path = new URL(url, location.origin).pathname
    if (!path.startsWith('/api/')) return original(input, init)
    await sleep(80)
    if (path === '/api/actuator/health') return json({ status: 'UP' })
    if (path === '/api/admin/plugins') return json({ code: 200, data: [] })
    return json({ code: 200, data: null })
  }
}

const json = (body: unknown) =>
  new Response(JSON.stringify(body), { status: 200, headers: { 'Content-Type': 'application/json' } })

export function installDemo() {
  request.defaults.adapter = demoAdapter
  axios.defaults.adapter = demoAdapter
  ;(window as any).EventSource = DemoEventSource
  installFetch()
  console.info('[demo] Forgent 演示模式已启用：所有数据均为本地模拟')
}
