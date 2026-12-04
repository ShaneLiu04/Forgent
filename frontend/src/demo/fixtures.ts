/**
 * 演示模式数据。仅在 `vite --mode demo` 下被动态加载，生产构建不会打包。
 * 字段结构与后端接口保持一致，便于真实 UI 在无后端时完整渲染。
 */

const now = Date.now()
const ago = (minutes: number) => new Date(now - minutes * 60_000).toISOString()
const day = (offset: number) => {
  const d = new Date(now - offset * 86_400_000)
  return `${d.getMonth() + 1}-${String(d.getDate()).padStart(2, '0')}`
}

export const demoUser = {
  id: 1,
  username: 'demo',
  nickname: '林知远',
  phone: '138****6021',
  email: 'demo@forgent.dev',
  phoneVerified: 1,
  emailVerified: 1,
  avatar: '',
  role: 'admin',
  preference: '偏好结构化回答，先给结论再给依据；技术问题附代码示例。',
  status: 1,
  createTime: ago(60 * 24 * 92),
  lastLogin: ago(3),
}

export const knowledgeBases = [
  {
    id: 101,
    name: 'Forgent 产品白皮书 v2.pdf',
    description: '产品定位、核心能力与部署架构',
    category: 'product',
    fileType: 'pdf',
    fileSize: 2_516_582,
    chunkCount: 186,
    status: 'ready',
    currentVersionId: 1003,
    createTime: ago(60 * 24 * 21),
    updateTime: ago(60 * 5),
  },
  {
    id: 102,
    name: 'RAG 工程实践手册.docx',
    description: '检索链路、切片策略与评测方法',
    category: 'tech',
    fileType: 'docx',
    fileSize: 1_153_434,
    chunkCount: 142,
    status: 'ready',
    currentVersionId: 1011,
    createTime: ago(60 * 24 * 18),
    updateTime: ago(60 * 26),
  },
  {
    id: 103,
    name: '多 Agent 协作协议设计.pdf',
    description: 'Planner / Reviewer 协作与 OTAC 循环',
    category: 'research',
    fileType: 'pdf',
    fileSize: 3_355_443,
    chunkCount: 0,
    status: 'processing',
    createTime: ago(4),
    updateTime: ago(1),
  },
  {
    id: 104,
    name: '安全基线 2026.pdf',
    description: '认证、令牌吊销、SSRF 与审计要求',
    category: 'legal',
    fileType: 'pdf',
    fileSize: 1_887_436,
    chunkCount: 121,
    status: 'ready',
    currentVersionId: 1021,
    createTime: ago(60 * 24 * 9),
    updateTime: ago(60 * 24 * 2),
  },
  {
    id: 105,
    name: 'Spring AI 1.1 迁移指南.md',
    description: 'ChatClient、Advisor 与工具调用迁移要点',
    category: 'tech',
    fileType: 'md',
    fileSize: 88_064,
    chunkCount: 48,
    status: 'ready',
    currentVersionId: 1031,
    createTime: ago(60 * 24 * 6),
    updateTime: ago(60 * 24 * 6),
  },
  {
    id: 106,
    name: '客服 FAQ 汇总.txt',
    description: '高频问题与标准答复',
    category: 'training',
    fileType: 'txt',
    fileSize: 327_680,
    chunkCount: 96,
    status: 'ready',
    currentVersionId: 1041,
    createTime: ago(60 * 24 * 3),
    updateTime: ago(60 * 24 * 3),
  },
  {
    id: 107,
    name: '旧版接口说明.docx',
    description: '',
    category: 'tech',
    fileType: 'docx',
    fileSize: 512_000,
    chunkCount: 0,
    status: 'failed',
    errorMsg: '解析失败：文档受密码保护',
    createTime: ago(60 * 30),
    updateTime: ago(60 * 30),
  },
]

export const kbVersions = [
  {
    id: 1003,
    kbId: 101,
    versionNo: 3,
    versionLabel: 'v2.1',
    fileSize: 2_516_582,
    fileHash: '9f2c…e81a',
    chunkCount: 186,
    status: 'published',
    changeSummary: '新增 12 / 修改 7 / 删除 2 个切片',
    createTime: ago(60 * 5),
  },
  {
    id: 1002,
    kbId: 101,
    versionNo: 2,
    versionLabel: 'v2.0',
    fileSize: 2_401_220,
    fileHash: '41ab…07cd',
    chunkCount: 169,
    status: 'archived',
    changeSummary: '重写部署章节',
    createTime: ago(60 * 24 * 7),
  },
  {
    id: 1001,
    kbId: 101,
    versionNo: 1,
    versionLabel: 'v1.0',
    fileSize: 1_980_112,
    fileHash: 'c07e…5b19',
    chunkCount: 151,
    status: 'archived',
    changeSummary: '初始版本',
    createTime: ago(60 * 24 * 21),
  },
]

export const conversations = [
  { id: 9001, title: 'RAG 检索链是如何保证答案可追溯的？', messageCount: 2, lastActive: ago(2), createTime: ago(2) },
  { id: 9002, title: '令牌吊销与改密后的会话失效策略', messageCount: 4, lastActive: ago(48), createTime: ago(50) },
  {
    id: 9003,
    title: '对比 Spring AI 1.0 与 1.1 的工具调用',
    messageCount: 6,
    lastActive: ago(60 * 5),
    createTime: ago(60 * 5),
  },
  {
    id: 9004,
    title: '客服 FAQ 中退款时效的标准答复',
    messageCount: 2,
    lastActive: ago(60 * 27),
    createTime: ago(60 * 27),
  },
  {
    id: 9005,
    title: '多 Agent 协作的重规划触发条件',
    messageCount: 8,
    lastActive: ago(60 * 24 * 3),
    createTime: ago(60 * 24 * 3),
  },
]

export interface DemoAnswer {
  intent: string
  rewritten: string
  content: string
  sources: Array<{
    index: number
    name: string
    chapter: string
    pageNumber: number
    content: string
    score: number
    chunkId: string
  }>
}

export const answers: Array<{ match: RegExp; answer: DemoAnswer }> = [
  {
    match: /rag|检索|追溯|溯源|来源/i,
    answer: {
      intent: 'KNOWLEDGE_QA',
      rewritten: 'Forgent RAG 七步检索链 答案溯源 机制',
      content: `**结论：** Forgent 用「多路召回 → 融合去重 → 重排 → 句子级溯源」四道工序，让每一句回答都能定位到原文切片。[1][2]

### 检索链路
1. **查询改写**：补全指代、扩展同义词，复杂问题拆成子查询。
2. **多路召回**：Milvus 向量检索与 Lucene BM25 并行，各取 Top-20。[1]
3. **RRF 融合**：按 \`1 / (k + rank)\` 合并两路排名，并以 *知识库 + 内容哈希* 去重，跨路命中的切片标记为 \`HYBRID\`。[2]
4. **交叉编码重排**：保留最相关的 5 个切片，压缩后注入上下文。

### 为什么可追溯
| 环节 | 记录的内容 |
|---|---|
| 召回 | 每个切片的来源文档、章节、页码 |
| 生成 | 答案按句拆分，逐句计算与切片的覆盖度 |
| 存档 | \`qa_message.provenance\` 持久化完整溯源 JSON |

\`\`\`java
// RRFFusion：融合后按内容去重
String key = kbId + ":" + sha256(normalize(content));
\`\`\`

> 置信度不足时会走兜底回答，并在界面上明确标注，不会把猜测当事实。[3]`,
      sources: [
        {
          index: 1,
          name: 'RAG 工程实践手册.docx',
          chapter: '第 3 章 多路召回',
          pageNumber: 24,
          content: '向量检索擅长语义近似，BM25 擅长精确术语，两路并行召回后再融合，可显著提升长尾问题的召回率。',
          score: 0.92,
          chunkId: 'c-102-031',
        },
        {
          index: 2,
          name: 'Forgent 产品白皮书 v2.pdf',
          chapter: '4.2 RRF 融合与去重',
          pageNumber: 17,
          content: 'RRF 以排名而非分数合并结果，避免不同检索器分数尺度不一致；融合时按知识库与规范化内容哈希去重。',
          score: 0.88,
          chunkId: 'c-101-077',
        },
        {
          index: 3,
          name: 'RAG 工程实践手册.docx',
          chapter: '第 6 章 兜底策略',
          pageNumber: 51,
          content: '当重排后最高分低于阈值时，系统返回兜底回答并在响应元数据中标记 fallback，前端据此提示用户。',
          score: 0.81,
          chunkId: 'c-102-118',
        },
      ],
    },
  },
  {
    match: /安全|令牌|token|权限|登录|密码/i,
    answer: {
      intent: 'KNOWLEDGE_QA',
      rewritten: '令牌吊销 改密 会话失效 策略',
      content: `**结论：** 改密、禁用账号或调整角色后，该用户此前签发的所有令牌立即失效；退出登录只吊销当前令牌。[1]

- **按 jti 吊销**：退出登录时写入 Redis，TTL 与令牌剩余有效期一致。
- **按用户生效起点**：改密等敏感操作记录时间戳，签发时间早于它的令牌一律拒绝。[1]
- **存储位置**：令牌只放在 HttpOnly + SameSite Cookie 中，前端脚本读不到，XSS 无法窃取。[2]

> 机器接口（告警 webhook、指标抓取）不走用户会话，使用独立的 Bearer 共享令牌，并做常量时间比较。[2]`,
      sources: [
        {
          index: 1,
          name: '安全基线 2026.pdf',
          chapter: '2.3 会话与令牌',
          pageNumber: 9,
          content: '敏感操作后须使既有令牌失效；推荐以用户级生效时间戳配合 jti 黑名单实现。',
          score: 0.94,
          chunkId: 'c-104-021',
        },
        {
          index: 2,
          name: '安全基线 2026.pdf',
          chapter: '2.5 机器对机器接口',
          pageNumber: 12,
          content: '无用户会话的接口应使用独立共享令牌，令牌未配置时一律拒绝访问。',
          score: 0.86,
          chunkId: 'c-104-033',
        },
      ],
    },
  },
  {
    match: /agent|协作|任务|规划|重规划/i,
    answer: {
      intent: 'KNOWLEDGE_QA',
      rewritten: '多 Agent 协作 重规划 触发条件 OTAC',
      content: `**结论：** 当 Reviewer 判定输出不达标时触发重规划，CraftEngine 会丢弃旧计划、带着审查意见回到 Think 阶段。[1]

1. **Observe**：收集各步骤输出与预算消耗。
2. **Think**：Planner 生成 DAG 计划，校验依赖存在、无环、工具在白名单内。[2]
3. **Act**：Swarm 按拓扑层并行执行，模型选择与租户上下文随任务传递。
4. **Check**：Reviewer 给出 \`COMPLETE / REPLAN / HUMAN\` 判定。

轮次耗尽前，已经 \`COMPLETE\` 的结果不会被覆盖。[1]`,
      sources: [
        {
          index: 1,
          name: 'Forgent 产品白皮书 v2.pdf',
          chapter: '5.1 OTAC 循环',
          pageNumber: 22,
          content: 'Reviewer 返回 REPLAN 时，编排层携带反馈重新规划，而不是原样重跑旧计划。',
          score: 0.9,
          chunkId: 'c-101-102',
        },
        {
          index: 2,
          name: 'Forgent 产品白皮书 v2.pdf',
          chapter: '5.2 计划校验',
          pageNumber: 23,
          content: 'LLM 生成的计划需通过步骤数、依赖、无环与工具白名单校验，失败则回退模板计划。',
          score: 0.84,
          chunkId: 'c-101-105',
        },
      ],
    },
  },
]

export const fallbackAnswer = (question: string): DemoAnswer => ({
  intent: 'KNOWLEDGE_QA',
  rewritten: question,
  content: `关于「${question}」，我在已选知识库中找到了相关内容：[1]

- Forgent 以 **Craft Engine** 为核心，把一个目标拆成可执行、可审查的步骤。
- 知识问答走七步 RAG 检索链，答案逐句标注来源。[1]
- 复杂任务交给多 Agent 协作，Reviewer 负责把关质量。

如果需要更具体的结论，可以缩小检索范围或补充上下文。`,
  sources: [
    {
      index: 1,
      name: 'Forgent 产品白皮书 v2.pdf',
      chapter: '1.1 产品定位',
      pageNumber: 3,
      content: 'Forgent 是目标驱动的 Agentic 知识工作台：以知识为底座，以 Agent 协作完成交付。',
      score: 0.78,
      chunkId: 'c-101-004',
    },
  ],
})

export function provenanceFor(answer: DemoAnswer) {
  const sentences = answer.content
    .replace(/```[\s\S]*?```/g, '')
    .split(/(?<=[。！？])/)
    .map((s) => s.replace(/[#>*|`-]/g, '').trim())
    .filter((s) => s.length > 12)
    .slice(0, 4)
  return sentences.map((sentence, i) => ({
    sentenceIndex: i,
    sentence,
    references: answer.sources.slice(0, 2).map((s) => ({
      chunkId: s.chunkId,
      source: 'knowledge_base',
      documentName: s.name,
      score: Math.max(0.6, s.score - i * 0.04),
      snippet: s.content,
    })),
  }))
}

export function historyFor(conversationId: number) {
  const conv = conversations.find((c) => c.id === conversationId) || conversations[0]!
  const hit = answers.find((a) => a.match.test(conv.title))?.answer || fallbackAnswer(conv.title)
  return [
    {
      id: conversationId * 10 + 1,
      conversationId,
      role: 'user',
      content: conv.title,
      createTime: conv.createTime,
      feedback: 0,
    },
    {
      id: conversationId * 10 + 2,
      conversationId,
      role: 'assistant',
      content: hit.content,
      sources: hit.sources,
      provenance: provenanceFor(hit),
      retrievalLog: {
        originalQuery: conv.title,
        rewrittenQuery: hit.rewritten,
        vectorResults: 20,
        bm25Results: 20,
        rrfCount: 27,
        rerankTop: 5,
        isFallback: false,
      },
      feedback: 1,
      responseTime: 2140,
      createTime: conv.lastActive,
    },
  ]
}

export const dashboard = {
  totalUsers: 128,
  totalConversations: 3_482,
  totalMessages: 18_904,
  totalKnowledge: 6,
  periodMessages: 2_317,
  trends: { totalMessages: 18, totalKnowledge: 20, totalUsers: 9, periodMessages: 24 },
  dailyTrend: [13, 12, 11, 10, 9, 8, 7, 6, 5, 4, 3, 2, 1, 0].map((o, i) => ({
    date: day(o),
    count: Math.round(220 + 90 * Math.sin(i / 2) + i * 14 + (i % 3) * 21),
  })),
  categoryDistribution: [
    { name: '产品文档', value: 186 },
    { name: '技术规范', value: 190 },
    { name: '安全合规', value: 121 },
    { name: '运营', value: 96 },
  ],
  fallbackStats: { total: 2317, fallback: 74, normal: 2243, fallbackRate: '3.2%' },
  feedbackStats: { useful: 612, useless: 41, satisfactionRate: '93.7%' },
  hotKeywords: [
    { name: 'RRF', value: 182 },
    { name: '令牌吊销', value: 146 },
    { name: '重规划', value: 131 },
    { name: '切片策略', value: 118 },
    { name: 'SSRF', value: 97 },
    { name: '多模态', value: 86 },
    { name: '退款时效', value: 74 },
    { name: 'Spring AI', value: 69 },
    { name: '评测', value: 58 },
    { name: 'MCP', value: 51 },
  ],
  toolDistribution: [
    { name: 'knowledge_search', value: 1240, percentage: 46, status: 'active' },
    { name: 'web_search', value: 512, percentage: 19, status: 'active' },
    { name: 'code_runner', value: 388, percentage: 14, status: 'active' },
    { name: 'memory_recall', value: 341, percentage: 13, status: 'active' },
    { name: 'browser', value: 214, percentage: 8, status: 'disabled' },
  ],
  hotKb: [
    { kbId: 102, kbName: 'RAG 工程实践手册.docx', queryCount: 842, status: 'ready' },
    { kbId: 101, kbName: 'Forgent 产品白皮书 v2.pdf', queryCount: 731, status: 'ready' },
    { kbId: 104, kbName: '安全基线 2026.pdf', queryCount: 455, status: 'ready' },
    { kbId: 106, kbName: '客服 FAQ 汇总.txt', queryCount: 289, status: 'ready' },
  ],
}

export const craftPlan = (goal: string) => [
  {
    id: 's1',
    name: '明确目标与范围',
    description: `拆解「${goal.slice(0, 24)}」的交付物与验收标准`,
    order: 1,
    status: 'PENDING',
    priority: 'HIGH',
    tools: [],
    dependencies: [],
    checkpoint: false,
  },
  {
    id: 's2',
    name: '检索知识库',
    description: '向量 + BM25 召回相关切片并融合去重',
    order: 2,
    status: 'PENDING',
    priority: 'HIGH',
    tools: ['knowledge_search'],
    dependencies: ['s1'],
    checkpoint: false,
  },
  {
    id: 's3',
    name: '补充外部信息',
    description: '联网检索最新公开资料并交叉验证',
    order: 2,
    status: 'PENDING',
    priority: 'MEDIUM',
    tools: ['web_search'],
    dependencies: ['s1'],
    checkpoint: false,
  },
  {
    id: 's4',
    name: '分析与撰写',
    description: '综合证据生成结构化报告初稿',
    order: 3,
    status: 'PENDING',
    priority: 'HIGH',
    tools: [],
    dependencies: ['s2', 's3'],
    checkpoint: false,
  },
  {
    id: 's5',
    name: '质量审查',
    description: 'Reviewer 从事实性、完整性、安全性、格式四维评分',
    order: 4,
    status: 'PENDING',
    priority: 'HIGH',
    tools: [],
    dependencies: ['s4'],
    checkpoint: true,
  },
]

export const craftOutput = (goal: string) => `## ${goal}

**摘要：** 基于 3 个知识库与 6 篇公开资料，结论是 *混合检索 + 句子级溯源* 能在不牺牲速度的前提下显著降低幻觉。

### 关键发现
1. **召回**：向量与 BM25 并行召回，长尾问题命中率提升明显。
2. **融合**：RRF 以排名合并，避免分数尺度不一致；按内容哈希去重。
3. **可信**：答案逐句绑定来源，低置信度时如实兜底。

### 建议
| 优先级 | 行动 | 负责角色 |
|---|---|---|
| P0 | 为核心知识库建立评测集，跟踪 Recall@5 | 分析师 |
| P1 | 开启查询意图缓存，按用户与知识库隔离 | 工程师 |
| P2 | 每周复盘兜底样本，补齐文档空白 | 运营 |

> Reviewer 评分：事实性 0.92 · 完整性 0.88 · 安全性 1.00 · 格式 0.95`

export const craftTrace = [
  '[T] 分析目标并制定计划',
  '[A] 研究员：knowledge_search 召回 27 个切片，去重后保留 19 个',
  '[A] 研究员：web_search 获取 6 篇公开资料',
  '[O] 两路信息一致性 0.91，无冲突',
  '[A] 写手：生成报告初稿（1,846 tokens）',
  '[C] Reviewer：四维评分均高于阈值，判定 COMPLETE',
]

export const craftHistory = [
  {
    craftId: 'cf-7a21',
    goal: '调研企业知识库 RAG 方案并给出选型建议',
    taskType: 'RESEARCH_REPORT',
    executionMode: 'COMPLEX',
    status: 'COMPLETED',
    tokenUsed: 18240,
    elapsedMs: 41200,
    qualityScore: 0.91,
    createTime: ago(60 * 3),
  },
  {
    craftId: 'cf-6c02',
    goal: '对比三家向量数据库的运维成本',
    taskType: 'COMPARATIVE_ANALYSIS',
    executionMode: 'COMPLEX',
    status: 'COMPLETED',
    tokenUsed: 12650,
    elapsedMs: 33800,
    qualityScore: 0.87,
    createTime: ago(60 * 26),
  },
  {
    craftId: 'cf-5e9d',
    goal: '为客服 FAQ 生成培训测验',
    taskType: 'DOCUMENT_CREATION',
    executionMode: 'COLLABORATIVE',
    status: 'PAUSED',
    tokenUsed: 4310,
    elapsedMs: 9100,
    qualityScore: 0,
    createTime: ago(60 * 50),
  },
]

export const mcpTools = [
  {
    id: 1,
    name: 'knowledge_search',
    description: '在指定知识库中执行混合检索并返回带来源的切片',
    mode: 'embedded',
    callCount: 12_408,
    avgLatencyMs: 182,
    status: 'active',
    createTime: ago(60 * 24 * 40),
    updateTime: ago(30),
  },
  {
    id: 2,
    name: 'web_search',
    description: 'Tavily 实时网页搜索，结果经 SSRF 校验后抓取正文',
    mode: 'remote',
    callCount: 5_120,
    avgLatencyMs: 1_240,
    status: 'active',
    createTime: ago(60 * 24 * 40),
    updateTime: ago(60),
  },
  {
    id: 3,
    name: 'code_runner',
    description: '在隔离沙箱中执行 Python 代码片段',
    mode: 'remote',
    callCount: 3_884,
    avgLatencyMs: 860,
    status: 'active',
    createTime: ago(60 * 24 * 32),
    updateTime: ago(60 * 3),
  },
  {
    id: 4,
    name: 'memory_recall',
    description: '读取语义 / 情景 / 程序性长期记忆',
    mode: 'embedded',
    callCount: 3_410,
    avgLatencyMs: 64,
    status: 'active',
    createTime: ago(60 * 24 * 32),
    updateTime: ago(60 * 7),
  },
  {
    id: 5,
    name: 'browser',
    description: 'Playwright 浏览器自动化，逐跳校验出站地址',
    mode: 'remote',
    callCount: 2_140,
    avgLatencyMs: 2_960,
    status: 'disabled',
    createTime: ago(60 * 24 * 20),
    updateTime: ago(60 * 24),
  },
  {
    id: 6,
    name: 'tech_blog_fetch',
    description: '抓取白名单内的技术博客并生成摘要',
    mode: 'embedded',
    callCount: 980,
    avgLatencyMs: 1_480,
    status: 'active',
    createTime: ago(60 * 24 * 12),
    updateTime: ago(60 * 12),
  },
]

export const users = [
  {
    id: 1,
    username: 'demo',
    nickname: '林知远',
    role: 'admin',
    status: 1,
    phone: '138****6021',
    email: 'demo@forgent.dev',
    createTime: ago(60 * 24 * 92),
    lastLogin: ago(3),
  },
  {
    id: 2,
    username: 'chen.yu',
    nickname: '陈语',
    role: 'user',
    status: 1,
    phone: '139****1180',
    email: 'chen.yu@forgent.dev',
    createTime: ago(60 * 24 * 60),
    lastLogin: ago(42),
  },
  {
    id: 3,
    username: 'zhao.ming',
    nickname: '赵明',
    role: 'user',
    status: 1,
    phone: '',
    email: 'zhao.ming@forgent.dev',
    createTime: ago(60 * 24 * 33),
    lastLogin: ago(60 * 5),
  },
  {
    id: 4,
    username: 'wang.lei',
    nickname: '王磊',
    role: 'admin',
    status: 1,
    phone: '137****5502',
    email: '',
    createTime: ago(60 * 24 * 20),
    lastLogin: ago(60 * 24),
  },
  {
    id: 5,
    username: 'li.na',
    nickname: '李娜',
    role: 'user',
    status: 0,
    phone: '',
    email: 'li.na@forgent.dev',
    createTime: ago(60 * 24 * 12),
    lastLogin: ago(60 * 24 * 9),
  },
]

export const alerts = [
  {
    fingerprint: 'a1',
    alertName: 'AgentCraftHighFirstTokenLatency',
    status: 'firing',
    severity: 'warning',
    summary: 'LLM 首 token 延迟过高',
    description: '近 5 分钟平均首 token 延迟 5.8s，超过 5s 阈值',
    labels: { instance: 'backend-1' },
    startsAt: ago(12),
    receivedAt: ago(12),
  },
  {
    fingerprint: 'a2',
    alertName: 'AgentCraftDocumentProcessingFailing',
    status: 'resolved',
    severity: 'critical',
    summary: '文档处理失败',
    description: '旧版接口说明.docx 解析失败：文档受密码保护',
    labels: { instance: 'worker-1' },
    startsAt: ago(60 * 30),
    endsAt: ago(60 * 29),
    receivedAt: ago(60 * 30),
  },
  {
    fingerprint: 'a3',
    alertName: 'AgentCraftReflectionFailing',
    status: 'resolved',
    severity: 'warning',
    summary: '反思校验频繁失败',
    description: '自反思未通过比例 34%，已恢复',
    labels: { instance: 'backend-2' },
    startsAt: ago(60 * 26),
    endsAt: ago(60 * 25),
    receivedAt: ago(60 * 26),
  },
]

export const loginLogs = Array.from({ length: 6 }, (_, i) => ({
  id: i + 1,
  userId: 1,
  ip: `10.12.${8 + i}.${40 + i * 7}`,
  userAgent: i % 2 ? 'Safari 18 · macOS' : 'Edge 131 · Windows',
  location: i % 3 ? '上海' : '杭州',
  status: i === 4 ? 0 : 1,
  loginTime: ago(3 + i * 60 * 17),
}))

export const auditMessages = Array.from({ length: 12 }, (_, i) => ({
  id: 5000 + i,
  conversationId: 9001 + (i % 5),
  userId: 1 + (i % 4),
  role: i % 2 ? 'assistant' : 'user',
  contentPreview: conversations[i % 5]!.title,
  sourcesCount: i % 2 ? 2 + (i % 3) : 0,
  isFallback: i === 7 ? 1 : 0,
  feedback: i % 2 ? (i % 5 === 0 ? -1 : 1) : 0,
  responseTime: i % 2 ? 1400 + i * 90 : 0,
  createTime: ago(i * 37),
}))
