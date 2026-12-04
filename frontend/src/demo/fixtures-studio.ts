/**
 * 演示模式：Studio（Skills / Agent / 输出中心 / 笔记 / Wiki / 成长画像）。
 * 数据保存在内存里，增删改在本次页面会话内生效，接口形状与后端 VO 一致。
 */
import type {
  Skill,
  CustomAgent,
  GeneratedOutput,
  Note,
  NoteLink,
  WikiPage,
  WikiPageNode,
  GrowthProfile,
  StudioRunResult,
} from '@/api/studio'

type Ctx = { match: RegExpMatchArray; params: Record<string, any>; body: any }
type Handler = (ctx: Ctx) => unknown

/** 与后端 LocalDateTime 序列化一致：本地时间、不带时区后缀 */
const localIso = (ms: number) => new Date(ms - new Date(ms).getTimezoneOffset() * 60_000).toISOString().slice(0, 19)
const ago = (minutes: number) => localIso(Date.now() - minutes * 60_000)
const now = () => ago(0)
const ids = { skill: 100, agent: 10, output: 10, note: 20, wiki: 5, page: 50 }

function page<T>(records: T[], params: Record<string, any> = {}) {
  const size = Number(params.size) || 20
  const current = Number(params.page) || 1
  return {
    records: records.slice((current - 1) * size, current * size),
    total: records.length,
    size,
    current,
    pages: Math.max(1, Math.ceil(records.length / size)),
  }
}

function demoError(message: string): never {
  throw Object.assign(new Error(message), { demoMessage: message })
}

// ─────────────────────────── Skills ───────────────────────────

const skills: Skill[] = [
  {
    id: 1,
    skillKey: 'builtin-paper-reading',
    name: '论文精读',
    category: 'reading',
    description: '提炼研究问题、方法、实验结论与局限，附关键概念解释。',
    promptTemplate: '请精读以下论文内容，按「研究问题 / 方法 / 实验 / 结论 / 局限」输出：\n\n{{input}}',
    exampleInput: 'Retrieval-Augmented Generation for Knowledge-Intensive NLP Tasks 的摘要与方法章节……',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 2,
    skillKey: 'builtin-code-review',
    name: '代码审查',
    category: 'coding',
    description: '按正确性、安全、性能、可读性逐项审查，给出可直接应用的修改建议。',
    promptTemplate: '你是资深工程师，请审查下面的代码：\n\n{{input}}',
    exampleInput: 'public User find(String id) { return jdbc.query("select * from user where id=" + id); }',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 3,
    skillKey: 'builtin-meeting-minutes',
    name: '会议纪要',
    category: 'writing',
    description: '把零散的会议记录整理成结论、待办（负责人 + 截止时间）与风险。',
    promptTemplate: '把以下会议记录整理为纪要：\n\n{{input}}',
    exampleInput: '周一例会：小王说向量库扩容要两周，老李担心预算；决定先压测再定……',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 4,
    skillKey: 'builtin-contract-risk',
    name: '合同风险扫描',
    category: 'review',
    description: '识别付款、违约、知识产权、保密等条款中的风险点并给出修改建议。',
    promptTemplate: '扫描以下合同条款的风险：\n\n{{input}}',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 5,
    skillKey: 'builtin-quiz-maker',
    name: '测验出题',
    category: 'reading',
    description: '根据资料生成单选、多选与简答题，附答案与解析。',
    promptTemplate: '基于下面的资料出 5 道题：\n\n{{input}}',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 6,
    skillKey: 'builtin-weekly-report',
    name: '周报生成',
    category: 'writing',
    description: '把本周工作流水整理成成果、数据、问题与下周计划。',
    promptTemplate: '根据以下工作记录写周报：\n\n{{input}}',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 7,
    skillKey: 'builtin-sql-explain',
    name: 'SQL 解读与优化',
    category: 'coding',
    description: '解释 SQL 的执行逻辑，指出索引与写法问题并给出优化版本。',
    promptTemplate: '解释并优化下面的 SQL：\n\n{{input}}',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 8,
    skillKey: 'builtin-faq-extract',
    name: 'FAQ 提炼',
    category: 'review',
    description: '从文档或聊天记录中提炼高频问题与标准答案。',
    promptTemplate: '从以下内容提炼 FAQ：\n\n{{input}}',
    builtin: 1,
    status: 'ACTIVE',
  },
  {
    id: 9,
    skillKey: 'skill-a1b2c3',
    name: 'RAG 方案评审',
    category: 'custom',
    description: '对照团队 RAG 规范检查召回、重排、引用与评测设计。',
    promptTemplate: '请按团队 RAG 规范评审以下方案：\n\n{{input}}',
    referenceDocs: '[102]',
    builtin: 0,
    status: 'ACTIVE',
    updateTime: ago(60 * 5),
  },
]

function skillRun(skill: Skill, input: string): StudioRunResult {
  const head = input.trim().replace(/\s+/g, ' ').slice(0, 40)
  return {
    output: `## ${skill.name} · 结果\n\n> 输入摘要：${head}${input.length > 40 ? '…' : ''}\n\n### 要点\n\n1. **核心结论**：内容结构清晰，关键论点有资料支撑 [1]。\n2. **需要关注**：部分表述缺少量化指标，建议补充对比数据 [2]。\n3. **下一步**：按优先级整理为可执行清单，并指定负责人与截止时间。\n\n| 维度 | 评估 | 建议 |\n| --- | --- | --- |\n| 完整性 | 良好 | 补充边界条件 |\n| 准确性 | 较好 | 核对引用来源 |\n| 可执行性 | 一般 | 拆分为具体任务 |\n\n_演示模式：结果为预置示例，接入模型后由真实 LLM 生成。_`,
    sources: [
      {
        index: 1,
        kbId: 102,
        sourceName: 'RAG 工程实践手册.docx',
        chapter: '第 3 章 召回与重排',
        page: 18,
        score: 0.86,
        snippet: '混合检索（向量 + BM25）配合 RRF 融合，可显著提升长尾问题的召回率……',
      },
      {
        index: 2,
        kbId: 101,
        sourceName: 'Forgent 产品白皮书 v2.pdf',
        chapter: '评测体系',
        page: 7,
        score: 0.74,
        snippet: '每次发布前以 Recall@5、Faithfulness 与引用准确率作为门禁指标……',
      },
    ],
    skills: [skill.name],
    latencyMs: 1830,
  }
}

const skillRoutes: Array<[string, RegExp, Handler]> = [
  [
    'get',
    /^\/v2\/studio\/skills$/,
    ({ params }) => {
      let list = skills.filter((s) => s.builtin === 1 || s.builtin === 0)
      if (params.scope === 'builtin') list = list.filter((s) => s.builtin === 1)
      if (params.scope === 'mine') list = list.filter((s) => s.builtin !== 1)
      if (params.category) list = list.filter((s) => s.category === params.category)
      if (params.keyword) list = list.filter((s) => `${s.name}${s.description}`.includes(params.keyword))
      return page(list, { ...params, size: params.size || 24 })
    },
  ],
  ['get', /^\/v2\/studio\/skills\/(\d+)$/, ({ match }) => skills.find((s) => s.id === Number(match[1]))],
  [
    'post',
    /^\/v2\/studio\/skills$/,
    ({ body }) => {
      const s: Skill = {
        ...body,
        id: ++ids.skill,
        skillKey: `skill-${ids.skill}`,
        builtin: 0,
        status: body.status || 'ACTIVE',
        updateTime: now(),
      }
      skills.push(s)
      return s
    },
  ],
  [
    'put',
    /^\/v2\/studio\/skills\/(\d+)$/,
    ({ match, body }) => {
      const s = skills.find((x) => x.id === Number(match[1]))
      if (s) Object.assign(s, body, { id: s.id, builtin: 0, updateTime: now() })
      return s
    },
  ],
  [
    'delete',
    /^\/v2\/studio\/skills\/(\d+)$/,
    ({ match }) => {
      const i = skills.findIndex((x) => x.id === Number(match[1]))
      if (i >= 0) skills.splice(i, 1)
      return null
    },
  ],
  [
    'post',
    /^\/v2\/studio\/skills\/(\d+)\/fork$/,
    ({ match }) => {
      const src = skills.find((x) => x.id === Number(match[1]))!
      const s: Skill = {
        ...src,
        id: ++ids.skill,
        skillKey: `skill-${ids.skill}`,
        name: `${src.name}（副本）`,
        builtin: 0,
        updateTime: now(),
      }
      skills.push(s)
      return s
    },
  ],
  [
    'post',
    /^\/v2\/studio\/skills\/(\d+)\/run$/,
    ({ match, body }) => skillRun(skills.find((x) => x.id === Number(match[1]))!, body?.input || ''),
  ],
]

// ─────────────────────────── Agents ───────────────────────────

const agents: CustomAgent[] = [
  {
    id: 1,
    agentKey: 'agent-research',
    name: '行业研究员',
    description: '检索内部资料，输出带引用的调研报告',
    systemPrompt: '你是一名严谨的行业研究员。回答必须基于检索到的资料并标注引用编号；资料不足时明确说明，不要编造。',
    temperature: 0.3,
    outputStyle: 'structured',
    kbIds: '[101,102]',
    status: 'ACTIVE',
    updateTime: ago(90),
  },
  {
    id: 2,
    agentKey: 'agent-security',
    name: '安全审查官',
    description: '依据安全基线审查方案，标注风险等级',
    systemPrompt: '你是安全审查官。按「高 / 中 / 低」风险分级列出问题，每条附依据与整改建议。',
    temperature: 0.1,
    outputStyle: 'structured',
    kbIds: '[104]',
    status: 'ACTIVE',
    updateTime: ago(60 * 20),
  },
  {
    id: 3,
    agentKey: 'agent-interviewer',
    name: 'Java 面试官',
    description: '模拟技术面试，逐题追问并给出评价',
    systemPrompt: '你是一名严格但友善的 Java 面试官。每次只问一个问题，根据回答追问细节，最后给出评分与改进建议。',
    temperature: 0.7,
    outputStyle: 'concise',
    kbIds: '',
    status: 'DISABLED',
    updateTime: ago(60 * 72),
  },
]
const bindings = new Map<number, number[]>([
  [1, [1, 9]],
  [2, [4]],
  [3, [2]],
])

const agentRoutes: Array<[string, RegExp, Handler]> = [
  ['get', /^\/v2\/studio\/agents$/, ({ params }) => page(agents, params)],
  ['get', /^\/v2\/studio\/agents\/(\d+)$/, ({ match }) => agents.find((a) => a.id === Number(match[1]))],
  [
    'post',
    /^\/v2\/studio\/agents$/,
    ({ body }) => {
      const a: CustomAgent = {
        ...body,
        id: ++ids.agent,
        agentKey: `agent-${ids.agent}`,
        status: body.status || 'ACTIVE',
        updateTime: now(),
      }
      agents.unshift(a)
      return a
    },
  ],
  [
    'put',
    /^\/v2\/studio\/agents\/(\d+)$/,
    ({ match, body }) => {
      const a = agents.find((x) => x.id === Number(match[1]))
      if (a) Object.assign(a, body, { id: a.id, updateTime: now() })
      return a
    },
  ],
  [
    'delete',
    /^\/v2\/studio\/agents\/(\d+)$/,
    ({ match }) => {
      const i = agents.findIndex((x) => x.id === Number(match[1]))
      if (i >= 0) agents.splice(i, 1)
      return null
    },
  ],
  [
    'get',
    /^\/v2\/studio\/agents\/(\d+)\/skills$/,
    ({ match }) => (bindings.get(Number(match[1])) || []).map((id) => skills.find((s) => s.id === id)).filter(Boolean),
  ],
  [
    'post',
    /^\/v2\/studio\/agents\/(\d+)\/skills$/,
    ({ match, body }) => (bindings.set(Number(match[1]), Array.isArray(body) ? body : []), null),
  ],
  [
    'post',
    /^\/v2\/studio\/agents\/(\d+)\/chat$/,
    ({ match, body }) => {
      const a = agents.find((x) => x.id === Number(match[1]))!
      const bound = (bindings.get(a.id!) || [])
        .map((id) => skills.find((s) => s.id === id)?.name)
        .filter(Boolean) as string[]
      const q = String(body?.message || '').slice(0, 60)
      const turn = (body?.history?.length || 0) / 2 + 1
      return {
        output: `**${a.name}**（第 ${turn} 轮）\n\n针对「${q}」，我的判断如下：\n\n1. 先明确目标与约束，再选择方案 [1]。\n2. 关键风险在于数据质量与评测口径，需要提前对齐。\n3. 建议先做小范围试点，用指标验证后再推广。\n\n需要我把它展开成详细方案吗？\n\n_演示模式：回复为预置示例。_`,
        sources: a.kbIds
          ? [
              {
                index: 1,
                kbId: 102,
                sourceName: 'RAG 工程实践手册.docx',
                page: 12,
                score: 0.81,
                snippet: '试点阶段以 200 条标注问题建立基线……',
              },
            ]
          : [],
        skills: bound,
        latencyMs: 1420,
      } satisfies StudioRunResult
    },
  ],
]

// ─────────────────────────── Outputs ───────────────────────────

const outputs: GeneratedOutput[] = [
  {
    id: 1,
    outputKey: 'out-7a21',
    title: 'RAG 方案选型建议',
    outputType: 'report',
    sourceType: 'craft',
    status: 'READY',
    createTime: ago(180),
    content:
      '## RAG 方案选型建议\n\n| 方案 | 召回率 | 成本 | 结论 |\n| --- | --- | --- | --- |\n| 纯向量 | 0.71 | 低 | 基线 |\n| 混合检索 + RRF | 0.84 | 中 | **推荐** |\n| 混合 + Cross 重排 | 0.89 | 高 | 关键场景启用 |\n\n建议默认启用混合检索，对高价值问答开启重排。',
  },
  {
    id: 2,
    outputKey: 'out-6c02',
    title: '客服 FAQ 培训测验',
    outputType: 'quiz',
    sourceType: 'skill',
    status: 'READY',
    createTime: ago(60 * 26),
    content:
      '### 单选题\n\n1. 用户申请退款后多久到账？\n   - A. 即时 B. 1–3 个工作日 C. 7 天\n   - **答案：B**\n\n2. 发票抬头填错如何处理？\n   - **答案：** 在订单详情页申请重开，原发票作废。',
  },
  {
    id: 3,
    outputKey: 'out-4b11',
    title: '安全基线差距清单',
    outputType: 'report',
    sourceType: 'agent',
    status: 'READY',
    createTime: ago(60 * 75),
    content:
      '## 差距清单\n\n- **高**：管理后台未强制 MFA\n- **中**：日志保留期 30 天，低于基线要求的 180 天\n- **低**：部分接口缺少速率限制',
  },
]

const outputRoutes: Array<[string, RegExp, Handler]> = [
  [
    'get',
    /^\/v2\/studio\/outputs$/,
    ({ params }) => {
      let list = outputs
      if (params.outputType) list = list.filter((o) => o.outputType === params.outputType)
      if (params.keyword) list = list.filter((o) => o.title.includes(params.keyword))
      return page(list, params)
    },
  ],
  ['get', /^\/v2\/studio\/outputs\/(\d+)$/, ({ match }) => outputs.find((o) => o.id === Number(match[1]))],
  [
    'post',
    /^\/v2\/studio\/outputs$/,
    ({ body }) => {
      const o: GeneratedOutput = {
        ...body,
        id: ++ids.output,
        outputKey: `out-${ids.output}`,
        status: 'READY',
        createTime: now(),
      }
      outputs.unshift(o)
      return o
    },
  ],
  [
    'put',
    /^\/v2\/studio\/outputs\/(\d+)$/,
    ({ match, body }) => {
      const o = outputs.find((x) => x.id === Number(match[1]))
      if (o) Object.assign(o, { title: body.title, outputType: body.outputType, content: body.content })
      return null
    },
  ],
  [
    'delete',
    /^\/v2\/studio\/outputs\/(\d+)$/,
    ({ match }) => {
      const i = outputs.findIndex((x) => x.id === Number(match[1]))
      if (i >= 0) outputs.splice(i, 1)
      return null
    },
  ],
]

// ─────────────────────────── Notes ───────────────────────────

const notes: Note[] = [
  {
    id: 1,
    title: 'RAG 学习地图',
    tags: '["RAG","索引"]',
    status: 'ACTIVE',
    updateTime: ago(30),
    content:
      '# RAG 学习地图\n\n按顺序掌握这几块：\n\n1. [[混合检索与 RRF]] —— 召回质量的地基\n2. [[Cross-Encoder 重排]] —— 精排提升 Top-K 命中\n3. [[引用溯源]] —— 让每句话都有出处\n4. [[RAG 评测指标]] —— 用数据说话\n\n> 进度：1、2 已完成，3 进行中。',
  },
  {
    id: 2,
    title: '混合检索与 RRF',
    tags: '["RAG","检索"]',
    status: 'ACTIVE',
    updateTime: ago(60 * 3),
    content:
      '# 混合检索与 RRF\n\n向量检索擅长语义相近，BM25 擅长关键词精确匹配，两者互补。\n\n**RRF 融合**：`score = Σ 1 / (k + rank_i)`，k 通常取 60，不需要对两路分数做归一化。\n\n相关：[[RAG 学习地图]]、[[Cross-Encoder 重排]]',
  },
  {
    id: 3,
    title: 'Cross-Encoder 重排',
    tags: '["RAG","检索"]',
    status: 'ACTIVE',
    updateTime: ago(60 * 26),
    content:
      '# Cross-Encoder 重排\n\n把 query 与候选文档拼接后打分，精度高但延迟也高，适合对 Top-50 做精排。\n\n- 延迟预算：P95 < 300ms\n- 降级策略：超时直接使用 RRF 排序\n\n上游见 [[混合检索与 RRF]]。',
  },
  {
    id: 4,
    title: 'RAG 评测指标',
    tags: '["RAG","评测"]',
    status: 'ACTIVE',
    updateTime: ago(60 * 50),
    content:
      '# RAG 评测指标\n\n| 指标 | 含义 |\n| --- | --- |\n| Recall@K | 相关文档是否进入前 K |\n| Faithfulness | 答案是否忠于检索内容 |\n| 引用准确率 | 引用编号是否指向正确片段 |\n\n回到 [[RAG 学习地图]]。',
  },
  {
    id: 5,
    title: '周会纪要 12-01',
    tags: '["会议"]',
    status: 'ACTIVE',
    updateTime: ago(60 * 72),
    content:
      '## 结论\n\n- 向量库先压测再扩容\n- 下周上线评测门禁\n\n## 待办\n\n- [ ] 小王：压测报告（周三）\n- [ ] 老李：预算评估（周五）',
  },
]

function excerpt(md?: string) {
  if (!md) return ''
  return md
    .replace(/```[\s\S]*?```/g, ' ')
    .replace(/\[\[([^\]|]+)(?:\|([^\]]+))?\]\]/g, '$1')
    .replace(/^\s{0,3}(#{1,6}|>|[-*+]|\d+\.)\s+/gm, '')
    .replace(/[*_`~|]/g, '')
    .replace(/\s+/g, ' ')
    .trim()
    .slice(0, 140)
}
notes.forEach((n) => (n.summary = excerpt(n.content)))

const linksOf = (content?: string) => [
  ...new Set([...(content || '').matchAll(/\[\[([^[\]|]{1,200})(?:\|[^[\]]{1,200})?\]\]/g)].map((m) => m[1]!.trim())),
]

const toLink = (n: Note): NoteLink => ({ noteId: n.id!, title: n.title, summary: n.summary, updateTime: n.updateTime })

function noteDetail(id: number) {
  const note = notes.find((n) => n.id === id)
  if (!note) return null
  const outgoing = linksOf(note.content).map((t) => {
    const target = notes.find((n) => n.title === t)
    return target ? toLink(target) : { noteId: null, title: t }
  })
  const backlinks = notes.filter((n) => n.id !== id && linksOf(n.content).includes(note.title)).map(toLink)
  return { note, outgoing, backlinks }
}

function applyNote(target: Note, body: Note) {
  const title = (body.title || '').trim()
  if (!title || title.includes('[[') || title.includes(']]')) demoError('标题不能为空、不超过 200 字且不能包含 [[ ]]')
  Object.assign(target, {
    title,
    content: body.content ?? '',
    tags: body.tags,
    summary: body.summary?.trim() || excerpt(body.content),
    status: body.status === 'ARCHIVED' ? 'ARCHIVED' : body.status === 'ACTIVE' ? 'ACTIVE' : target.status || 'ACTIVE',
    updateTime: now(),
  })
}

const noteRoutes: Array<[string, RegExp, Handler]> = [
  [
    'get',
    /^\/v2\/studio\/notes$/,
    ({ params }) => {
      let list = notes.filter((n) => n.status === (params.status || 'ACTIVE'))
      if (params.tag) list = list.filter((n) => (n.tags || '').includes(`"${params.tag}"`))
      if (params.keyword) list = list.filter((n) => `${n.title}${n.content}`.includes(params.keyword))
      list = [...list].sort((a, b) => (b.updateTime || '').localeCompare(a.updateTime || ''))
      return page(
        list.map((n) => ({ ...n, content: undefined })),
        { ...params, size: params.size || 50 }
      )
    },
  ],
  [
    'get',
    /^\/v2\/studio\/notes\/tags$/,
    () => {
      const counts = new Map<string, number>()
      notes
        .filter((n) => n.status === 'ACTIVE')
        .forEach((n) =>
          (JSON.parse(n.tags || '[]') as string[]).forEach((t) => counts.set(t, (counts.get(t) || 0) + 1))
        )
      return [...counts.entries()].sort((a, b) => b[1] - a[1]).map(([tag, count]) => ({ tag, count }))
    },
  ],
  ['get', /^\/v2\/studio\/notes\/(\d+)$/, ({ match }) => noteDetail(Number(match[1]))],
  [
    'post',
    /^\/v2\/studio\/notes$/,
    ({ body }) => {
      const n: Note = { id: ++ids.note, noteKey: `note-${ids.note}`, title: '' }
      applyNote(n, body)
      notes.unshift(n)
      return n
    },
  ],
  [
    'put',
    /^\/v2\/studio\/notes\/(\d+)$/,
    ({ match, body }) => {
      const n = notes.find((x) => x.id === Number(match[1]))
      if (n) applyNote(n, body)
      return n
    },
  ],
  [
    'delete',
    /^\/v2\/studio\/notes\/(\d+)$/,
    ({ match }) => {
      const i = notes.findIndex((x) => x.id === Number(match[1]))
      if (i >= 0) notes.splice(i, 1)
      return null
    },
  ],
  [
    'post',
    /^\/v2\/studio\/notes\/(\d+)\/summarize$/,
    ({ match }) => {
      const n = notes.find((x) => x.id === Number(match[1]))!
      n.summary = `（AI 摘要）${excerpt(n.content).slice(0, 60)}……核心在于理解各环节的取舍与衔接。`
      return n
    },
  ],
]

// ─────────────────────────── Wiki ───────────────────────────

const wikis = [
  {
    id: 1,
    wikiKey: 'wiki-rag',
    name: 'RAG 学习',
    description: '从检索到评测的系统化笔记与产出',
    tags: '["RAG","学习"]',
    status: 'ACTIVE',
    updateTime: ago(40),
  },
  {
    id: 2,
    wikiKey: 'wiki-ops',
    name: '运维手册',
    description: '部署、监控与故障处理',
    tags: '["运维"]',
    status: 'ACTIVE',
    updateTime: ago(60 * 30),
  },
]

const pages: (WikiPage & { id: number; wikiId: number; parentId: number; sortOrder: number })[] = [
  {
    id: 1,
    wikiId: 1,
    parentId: 0,
    sortOrder: 0,
    title: '总览',
    pageType: 'doc',
    updateTime: ago(40),
    content:
      '# RAG 学习空间\n\n这里汇总检索增强生成相关的笔记、调研产出与参考链接。\n\n- 先读「学习地图」\n- 再按模块深入\n- 方案选型见「产出」分组',
  },
  {
    id: 2,
    wikiId: 1,
    parentId: 0,
    sortOrder: 1,
    title: 'RAG 学习地图',
    pageType: 'note',
    refId: 1,
    updateTime: ago(30),
  },
  {
    id: 3,
    wikiId: 1,
    parentId: 2,
    sortOrder: 0,
    title: '混合检索与 RRF',
    pageType: 'note',
    refId: 2,
    updateTime: ago(60 * 3),
  },
  {
    id: 4,
    wikiId: 1,
    parentId: 2,
    sortOrder: 1,
    title: 'Cross-Encoder 重排',
    pageType: 'note',
    refId: 3,
    updateTime: ago(60 * 26),
  },
  {
    id: 5,
    wikiId: 1,
    parentId: 0,
    sortOrder: 2,
    title: '产出',
    pageType: 'doc',
    updateTime: ago(180),
    content: '调研与方案类产出。',
  },
  {
    id: 6,
    wikiId: 1,
    parentId: 5,
    sortOrder: 0,
    title: 'RAG 方案选型建议',
    pageType: 'output',
    refId: 1,
    updateTime: ago(180),
  },
  {
    id: 7,
    wikiId: 1,
    parentId: 0,
    sortOrder: 3,
    title: 'RRF 原论文',
    pageType: 'link',
    updateTime: ago(60 * 48),
    content: 'https://plg.uwaterloo.ca/~gvcormac/cormacksigir09-rrf.pdf',
  },
  {
    id: 8,
    wikiId: 2,
    parentId: 0,
    sortOrder: 0,
    title: '部署清单',
    pageType: 'doc',
    updateTime: ago(60 * 30),
    content: '1. 准备 MySQL / Redis / Milvus\n2. 配置模型密钥\n3. `docker compose up -d`',
  },
]

function buildTree(wikiId: number): WikiPageNode[] {
  const rows = pages.filter((p) => p.wikiId === wikiId)
  const nodes = new Map<number, WikiPageNode>(
    rows.map((p) => [
      p.id,
      {
        id: p.id,
        parentId: p.parentId,
        title: p.title || '',
        pageType: p.pageType || 'doc',
        refId: p.refId,
        sortOrder: p.sortOrder,
        updateTime: p.updateTime,
        children: [],
      },
    ])
  )
  const roots: WikiPageNode[] = []
  nodes.forEach((n) => (n.parentId && nodes.has(n.parentId) ? nodes.get(n.parentId)!.children.push(n) : roots.push(n)))
  const sort = (list: WikiPageNode[]) => {
    list.sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
    list.forEach((n) => sort(n.children))
  }
  sort(roots)
  return roots
}

function resolvePage(p: (typeof pages)[number]) {
  if (p.pageType === 'note') {
    const n = notes.find((x) => x.id === p.refId)
    return { ...p, title: n?.title || p.title, content: n ? n.content : '> 引用的内容已被删除或不可访问。' }
  }
  if (p.pageType === 'output') {
    const o = outputs.find((x) => x.id === p.refId)
    return { ...p, title: o?.title || p.title, content: o ? o.content : '> 引用的内容已被删除或不可访问。' }
  }
  return p
}

function refTitle(type?: string, refId?: number) {
  if (type === 'note') return notes.find((n) => n.id === refId)?.title
  if (type === 'output') return outputs.find((o) => o.id === refId)?.title
  return undefined
}

const wikiRoutes: Array<[string, RegExp, Handler]> = [
  [
    'get',
    /^\/v2\/studio\/wikis$/,
    () =>
      wikis.map((w) => ({
        ...w,
        tags: JSON.parse(w.tags || '[]'),
        pageCount: pages.filter((p) => p.wikiId === w.id).length,
      })),
  ],
  [
    'post',
    /^\/v2\/studio\/wikis$/,
    ({ body }) => {
      const w = {
        id: ++ids.wiki,
        wikiKey: `wiki-${ids.wiki}`,
        name: body.name,
        description: body.description,
        tags: body.tags || '[]',
        status: 'ACTIVE',
        updateTime: now(),
      }
      wikis.unshift(w)
      return w
    },
  ],
  [
    'put',
    /^\/v2\/studio\/wikis\/(\d+)$/,
    ({ match, body }) => {
      const w = wikis.find((x) => x.id === Number(match[1]))
      if (w)
        Object.assign(w, { name: body.name, description: body.description, tags: body.tags || '[]', updateTime: now() })
      return w
    },
  ],
  [
    'delete',
    /^\/v2\/studio\/wikis\/(\d+)$/,
    ({ match }) => {
      const id = Number(match[1])
      const i = wikis.findIndex((x) => x.id === id)
      if (i >= 0) wikis.splice(i, 1)
      for (let j = pages.length - 1; j >= 0; j--) if (pages[j]!.wikiId === id) pages.splice(j, 1)
      return null
    },
  ],
  ['get', /^\/v2\/studio\/wikis\/(\d+)\/tree$/, ({ match }) => buildTree(Number(match[1]))],
  [
    'get',
    /^\/v2\/studio\/wikis\/(\d+)\/pages\/(\d+)$/,
    ({ match }) => {
      const p = pages.find((x) => x.id === Number(match[2]))
      return p ? resolvePage(p) : null
    },
  ],
  [
    'post',
    /^\/v2\/studio\/wikis\/(\d+)\/pages$/,
    ({ match, body }) => {
      const wikiId = Number(match[1])
      const parentId = Number(body.parentId) || 0
      const siblings = pages.filter((p) => p.wikiId === wikiId && p.parentId === parentId)
      const isRef = body.pageType === 'note' || body.pageType === 'output'
      const p = {
        id: ++ids.page,
        wikiId,
        parentId,
        sortOrder: siblings.length ? Math.max(...siblings.map((s) => s.sortOrder)) + 1 : 0,
        title: body.title || refTitle(body.pageType, body.refId) || '未命名页面',
        pageType: body.pageType || 'doc',
        refId: isRef ? body.refId : undefined,
        content: isRef ? undefined : body.content || '',
        updateTime: now(),
      }
      pages.push(p)
      return p
    },
  ],
  [
    'put',
    /^\/v2\/studio\/wikis\/(\d+)\/pages\/(\d+)$/,
    ({ match, body }) => {
      const p = pages.find((x) => x.id === Number(match[2]))
      if (p) Object.assign(p, { title: body.title || p.title, content: body.content, updateTime: now() })
      return p
    },
  ],
  [
    'post',
    /^\/v2\/studio\/wikis\/(\d+)\/pages\/(\d+)\/move$/,
    ({ match, body }) => {
      const wikiId = Number(match[1])
      const p = pages.find((x) => x.id === Number(match[2]))!
      const parentId = Number(body.parentId) || 0
      const siblings = pages
        .filter((x) => x.wikiId === wikiId && x.parentId === parentId && x.id !== p.id)
        .sort((a, b) => a.sortOrder - b.sortOrder || a.id - b.id)
      const pos = body.position == null ? siblings.length : Math.min(Math.max(0, body.position), siblings.length)
      siblings.splice(pos, 0, p)
      p.parentId = parentId
      siblings.forEach((s, i) => (s.sortOrder = i))
      return null
    },
  ],
  [
    'delete',
    /^\/v2\/studio\/wikis\/(\d+)\/pages\/(\d+)$/,
    ({ match }) => {
      const doomed = new Set([Number(match[2])])
      let grew = true
      while (grew) {
        grew = false
        pages.forEach((p) => {
          if (!doomed.has(p.id) && doomed.has(p.parentId)) {
            doomed.add(p.id)
            grew = true
          }
        })
      }
      for (let j = pages.length - 1; j >= 0; j--) if (doomed.has(pages[j]!.id)) pages.splice(j, 1)
      return { deleted: doomed.size }
    },
  ],
]

// ─────────────────────────── Growth ───────────────────────────

function growthProfile(days: number): GrowthProfile {
  const n = Math.min(180, Math.max(7, days || 30))
  const activity = Array.from({ length: n }, (_, i) => {
    const d = new Date(Date.now() - (n - 1 - i) * 86_400_000)
    const wave = Math.sin(i * 0.9) + Math.cos(i * 0.37)
    const weekend = d.getDay() === 0 || d.getDay() === 6
    const q = Math.max(0, Math.round((wave + 1.2) * (weekend ? 1.2 : 3.2)) - (i % 11 === 3 ? 9 : 0))
    return { date: localIso(d.getTime()).slice(0, 10), questions: q, crafts: q > 4 ? Math.round(q / 4) : 0 }
  })
  const questions = activity.reduce((s, d) => s + d.questions, 0)
  const crafts = activity.reduce((s, d) => s + d.crafts, 0)
  const active = activity.map((d) => d.questions + d.crafts > 0)
  let longest = 0
  let run = 0
  active.forEach((a) => {
    run = a ? run + 1 : 0
    longest = Math.max(longest, run)
  })
  let current = 0
  for (let i = active.length - 1; i >= 0; i--) {
    if (active[i]) current++
    else if (i !== active.length - 1) break
  }
  const hours = [0, 0, 0, 0, 0, 0, 1, 2, 6, 14, 18, 15, 6, 8, 16, 19, 17, 12, 7, 9, 13, 11, 5, 2].map((v) =>
    Math.round((v * questions) / 200)
  )
  return {
    days: n,
    generatedAt: now(),
    totals: {
      questions,
      conversations: Math.round(questions / 4),
      crafts,
      craftsCompleted: Math.round(crafts * 0.86),
      notes: notes.length,
      outputs: outputs.length,
      agents: agents.length,
      skills: skills.filter((s) => s.builtin !== 1).length,
    },
    activity,
    activeDays: active.filter(Boolean).length,
    currentStreak: current,
    longestStreak: longest,
    hourDistribution: hours,
    topics: [
      ['检索', 34],
      ['RAG', 29],
      ['重排', 18],
      ['向量库', 16],
      ['评测', 14],
      ['Prompt', 12],
      ['Agent', 11],
      ['Milvus', 9],
      ['引用', 8],
      ['Spring AI', 7],
      ['缓存', 5],
      ['部署', 4],
    ].map(([name, count]) => ({ name: name as string, count: Math.max(1, Math.round(((count as number) * n) / 30)) })),
    formats: [
      { name: '表格', count: Math.round(n * 0.6) },
      { name: '步骤清单', count: Math.round(n * 0.45) },
      { name: '对比分析', count: Math.round(n * 0.3) },
      { name: '代码', count: Math.round(n * 0.2) },
    ],
    knowledgeBases: [
      { kbId: 102, name: 'RAG 工程实践手册.docx', count: Math.round(questions * 0.32) },
      { kbId: 101, name: 'Forgent 产品白皮书 v2.pdf', count: Math.round(questions * 0.21) },
      { kbId: 105, name: 'Spring AI 1.1 迁移指南.md', count: Math.round(questions * 0.12) },
      { kbId: 104, name: '安全基线 2026.pdf', count: Math.round(questions * 0.07) },
    ],
    quality: {
      likes: Math.round(questions * 0.18),
      dislikes: Math.round(questions * 0.03),
      fallbacks: 4,
      answers: questions,
      satisfaction: 0.86,
      avgCraftRating: 4.4,
    },
    gaps: [
      { question: 'Milvus 2.5 的分区键和 partition 有什么区别？', reason: 'fallback', time: ago(60 * 5) },
      { question: '怎么评估重排模型对延迟的影响？', reason: 'disliked', time: ago(60 * 28) },
      { question: 'Spring AI 的 ChatClient 如何做多轮记忆压缩？', reason: 'fallback', time: ago(60 * 52) },
    ],
  }
}

const growthRoutes: Array<[string, RegExp, Handler]> = [
  ['get', /^\/v2\/studio\/growth$/, ({ params }) => growthProfile(Number(params.days) || 30)],
  [
    'post',
    /^\/v2\/studio\/growth\/insight$/,
    () => ({
      markdown:
        '### 你的学习画像\n\n你是一位**以 RAG 工程为主线**的实践型学习者：提问集中在检索、重排与评测，偏好表格和步骤清单，工作日上午与下午各有一个高峰。\n\n### 优势\n\n- 持续性好，最长连续活跃超过一周\n- 善于沉淀：问答结果会整理成笔记并串联成学习地图\n\n### 建议\n\n1. **补齐盲区**：Milvus 分区与多轮记忆压缩两个问题未答好，建议把官方文档加入知识库后重新提问。\n2. **建立评测基线**：你已多次问到重排延迟，可用「RAG 评测」模块固定 200 条问题做回归。\n3. **复用能力**：把常用的方案评审流程固化为自定义 Skill，并绑定到「行业研究员」Agent。',
    }),
  ],
  [
    'post',
    /^\/v2\/studio\/growth\/sync-memory$/,
    () => ({
      memoryId: 'mem-demo-1',
      content:
        '用户画像：关注 RAG 检索、重排、评测与向量库；偏好表格、步骤清单与对比分析；常用知识库：RAG 工程实践手册、Forgent 产品白皮书；近期盲区：Milvus 分区、多轮记忆压缩。',
    }),
  ],
]

export const studioRoutes: Array<[string, RegExp, Handler]> = [
  ...skillRoutes,
  ...agentRoutes,
  ...outputRoutes,
  ...noteRoutes,
  ...wikiRoutes,
  ...growthRoutes,
]
