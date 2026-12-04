/** 演示模式：工作台与管理后台页面的模拟数据（字段与后端 VO 保持一致） */

const ago = (minutes: number) => new Date(Date.now() - minutes * 60_000).toISOString()

export const ragDatasets = [
  {
    id: 1,
    name: '核心产品问答 v3',
    description: '120 道覆盖产品、部署与计费的标注问题',
    status: 'ready',
    createTime: ago(60 * 24 * 9),
  },
  {
    id: 2,
    name: '安全合规抽检',
    description: '48 道来自安全基线的高风险问题',
    status: 'ready',
    createTime: ago(60 * 24 * 4),
  },
]

export const ragRuns = [
  {
    runId: 'run-0412',
    datasetId: 1,
    status: 'completed',
    totalQuestions: 120,
    completedQuestions: 120,
    metrics: {
      recallAtK: [0.71, 0.86, 0.92],
      mrr: 0.79,
      answerRelevance: 0.88,
      faithfulness: 0.93,
      contextPrecision: 0.81,
      averageLatencyMs: 1840,
    },
    createTime: ago(60 * 20),
  },
  {
    runId: 'run-0398',
    datasetId: 1,
    status: 'completed',
    totalQuestions: 120,
    completedQuestions: 120,
    metrics: {
      recallAtK: [0.64, 0.8, 0.87],
      mrr: 0.72,
      answerRelevance: 0.84,
      faithfulness: 0.89,
      contextPrecision: 0.74,
      averageLatencyMs: 2120,
    },
    createTime: ago(60 * 24 * 3),
  },
  {
    runId: 'run-0421',
    datasetId: 2,
    status: 'running',
    totalQuestions: 48,
    completedQuestions: 31,
    createTime: ago(6),
  },
]

export const experiments = [
  {
    id: 1,
    name: '重排模型对比',
    type: 'model',
    status: 'running',
    trafficPercent: 30,
    startTime: ago(60 * 24 * 2),
    createTime: ago(60 * 24 * 2),
    variants: [
      { id: 11, name: '对照组 · bge-reranker', weight: 50, modelName: 'bge-reranker-v2', status: 'active' },
      { id: 12, name: '实验组 · gte-rerank', weight: 50, modelName: 'gte-rerank', status: 'active' },
    ],
  },
  {
    id: 2,
    name: '回答风格 Prompt',
    type: 'prompt',
    status: 'completed',
    trafficPercent: 20,
    startTime: ago(60 * 24 * 12),
    endTime: ago(60 * 24 * 5),
    createTime: ago(60 * 24 * 12),
    variants: [
      { id: 21, name: '结论先行', weight: 50, status: 'active' },
      { id: 22, name: '分步推理', weight: 50, status: 'active' },
    ],
  },
  {
    id: 3,
    name: 'RRF K 常数调优',
    type: 'rag_param',
    status: 'draft',
    trafficPercent: 10,
    createTime: ago(60 * 3),
    variants: [
      { id: 31, name: 'k = 60', weight: 50, ragParamOverrides: '{"rrf_k":60}', status: 'active' },
      { id: 32, name: 'k = 30', weight: 50, ragParamOverrides: '{"rrf_k":30}', status: 'active' },
    ],
  },
]

type Row = [string, string, 'string' | 'integer' | 'float', string, string, string?, string?]
const configRows: Row[] = [
  ['llm.base_url', 'https://dashscope.aliyuncs.com/compatible-mode', 'string', 'connection', '服务基础地址'],
  ['llm.api_key', '', 'string', 'connection', 'API Key'],
  ['llm.embedding_model', 'text-embedding-v3', 'string', 'connection', '嵌入模型'],
  ['web_search.enabled', 'true', 'string', 'web_search', '启用联网搜索'],
  ['web_search.max_results', '5', 'integer', 'web_search', '最大结果数', '1', '20'],
  ['llm.model', 'qwen-plus', 'string', 'llm', '模型名称'],
  ['llm.chat_temperature', '0.7', 'float', 'llm', '对话模型 Temperature', '0', '2'],
  ['llm.max_tokens', '2048', 'integer', 'llm', '最大输出 Token', '256', '8192'],
  ['llm.timeout_seconds', '60', 'integer', 'llm', '请求超时（秒）', '10', '300'],
  ['rag.vector_top_k', '10', 'integer', 'rag', '向量召回 Top-K', '1', '50'],
  ['rag.bm25_top_k', '10', 'integer', 'rag', 'BM25 召回 Top-K', '1', '50'],
  ['rag.rrf_k_constant', '60', 'integer', 'rag', 'RRF K 常数', '1', '200'],
  ['rag.rerank_top_k', '5', 'integer', 'rag', '重排序 Top-K', '1', '20'],
  ['cache.enable', 'true', 'string', 'cache', '启用缓存'],
  ['cache.ttl_hours', '1', 'integer', 'cache', '缓存 TTL（小时）', '1', '720'],
  ['cache.freq_threshold', '2', 'integer', 'cache', '缓存频次阈值', '1', '100'],
  ['safety.enable_guard', 'true', 'string', 'safety', '启用安全过滤'],
  ['safety.max_retries', '2', 'integer', 'safety', '最大自纠错次数', '0', '5'],
  ['safety.confidence_threshold', '0.6', 'float', 'safety', '置信度阈值', '0', '1'],
]

export const aiConfigGrouped = configRows.reduce<Record<string, any[]>>(
  (acc, [key, value, type, group, label, min, max], i) => {
    ;(acc[group] ||= []).push({
      id: i + 1,
      configKey: key,
      configValue: value,
      valueType: type,
      groupName: group,
      label,
      description: '',
      defaultValue: value,
      minValue: min,
      maxValue: max,
    })
    return acc
  },
  {}
)

export const chatModels = ['qwen-max', 'qwen-plus', 'qwen-turbo', 'qwen-coder-plus', 'deepseek-v3']
export const embeddingModels = ['text-embedding-v3', 'text-embedding-v2', 'bge-m3']
