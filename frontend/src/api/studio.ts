import request from '@/utils/request'

/** 模型调用可能较慢，单独放宽超时 */
const LLM_TIMEOUT = 120_000

export interface PageResult<T> {
  records: T[]
  total: number
  current?: number
  size?: number
}

export interface StudioSource {
  index: number
  kbId?: number
  sourceName?: string
  chapter?: string
  page?: number
  score?: number
  snippet?: string
}

export interface StudioRunResult {
  output: string
  sources: StudioSource[]
  skills: string[]
  latencyMs: number
}

// ==================== Skills ====================

export type SkillCategory = 'reading' | 'review' | 'coding' | 'writing' | 'custom'

export interface Skill {
  id?: number
  skillKey?: string
  name: string
  description?: string
  category?: SkillCategory | string
  promptTemplate?: string
  exampleInput?: string
  exampleOutput?: string
  /** 参考知识库 ID 的 JSON 数组 */
  referenceDocs?: string
  status?: 'ACTIVE' | 'DISABLED' | string
  builtin?: number
  userId?: number
  updateTime?: string
}

export const skillApi = {
  list: (params: {
    scope?: 'all' | 'builtin' | 'mine'
    category?: string
    keyword?: string
    page?: number
    size?: number
  }) => request.get<unknown, PageResult<Skill>>('/v2/studio/skills', { params }),
  get: (id: number) => request.get<unknown, Skill>(`/v2/studio/skills/${id}`),
  create: (data: Skill) => request.post<unknown, Skill>('/v2/studio/skills', data),
  update: (id: number, data: Skill) => request.put<unknown, Skill>(`/v2/studio/skills/${id}`, data),
  remove: (id: number) => request.delete(`/v2/studio/skills/${id}`),
  fork: (id: number) => request.post<unknown, Skill>(`/v2/studio/skills/${id}/fork`),
  run: (id: number, input: string, kbIds: number[] = []) =>
    request.post<unknown, StudioRunResult>(`/v2/studio/skills/${id}/run`, { input, kbIds }, { timeout: LLM_TIMEOUT }),
}

// ==================== Agents ====================

export interface CustomAgent {
  id?: number
  agentKey?: string
  name: string
  description?: string
  systemPrompt?: string
  modelName?: string
  temperature?: number
  outputStyle?: 'concise' | 'detailed' | 'structured' | string
  /** 绑定知识库 ID 的 JSON 数组 */
  kbIds?: string
  toolIds?: string
  status?: 'ACTIVE' | 'DISABLED' | string
  createTime?: string
  updateTime?: string
}

export interface ChatTurn {
  role: 'user' | 'assistant'
  content: string
}

export const agentApi = {
  list: (keyword = '', page = 1, size = 50) =>
    request.get<unknown, PageResult<CustomAgent>>('/v2/studio/agents', { params: { keyword, page, size } }),
  get: (id: number) => request.get<unknown, CustomAgent>(`/v2/studio/agents/${id}`),
  create: (data: CustomAgent) => request.post<unknown, CustomAgent>('/v2/studio/agents', data),
  update: (id: number, data: CustomAgent) => request.put<unknown, CustomAgent>(`/v2/studio/agents/${id}`, data),
  remove: (id: number) => request.delete(`/v2/studio/agents/${id}`),
  skills: (id: number) => request.get<unknown, Skill[]>(`/v2/studio/agents/${id}/skills`),
  bindSkills: (id: number, skillIds: number[]) => request.post(`/v2/studio/agents/${id}/skills`, skillIds),
  chat: (id: number, message: string, history: ChatTurn[]) =>
    request.post<unknown, StudioRunResult>(
      `/v2/studio/agents/${id}/chat`,
      { message, history },
      { timeout: LLM_TIMEOUT }
    ),
}

// ==================== Outputs ====================

export interface GeneratedOutput {
  id?: number
  outputKey?: string
  title: string
  outputType: string
  sourceType?: string
  sourceId?: number
  content?: string
  metadata?: string
  status?: string
  createTime?: string
  updateTime?: string
}

export const outputApi = {
  list: (params: { outputType?: string; keyword?: string; page?: number; size?: number }) =>
    request.get<unknown, PageResult<GeneratedOutput>>('/v2/studio/outputs', { params }),
  get: (id: number) => request.get<unknown, GeneratedOutput>(`/v2/studio/outputs/${id}`),
  create: (data: GeneratedOutput) => request.post<unknown, GeneratedOutput>('/v2/studio/outputs', data),
  update: (id: number, data: GeneratedOutput) => request.put(`/v2/studio/outputs/${id}`, data),
  remove: (id: number) => request.delete(`/v2/studio/outputs/${id}`),
}

// ==================== Notes ====================

export interface Note {
  id?: number
  noteKey?: string
  title: string
  content?: string
  summary?: string
  /** 标签 JSON 数组 */
  tags?: string
  kbReferences?: string
  outputReferences?: string
  status?: 'ACTIVE' | 'ARCHIVED' | string
  createTime?: string
  updateTime?: string
}

export interface NoteLink {
  noteId: number | null
  title: string
  summary?: string
  updateTime?: string
}

export interface NoteDetail {
  note: Note
  outgoing: NoteLink[]
  backlinks: NoteLink[]
}

export const noteApi = {
  list: (params: { keyword?: string; tag?: string; status?: string; page?: number; size?: number }) =>
    request.get<unknown, PageResult<Note>>('/v2/studio/notes', { params }),
  tags: () => request.get<unknown, { tag: string; count: number }[]>('/v2/studio/notes/tags'),
  detail: (id: number) => request.get<unknown, NoteDetail>(`/v2/studio/notes/${id}`),
  create: (data: Note) => request.post<unknown, Note>('/v2/studio/notes', data),
  update: (id: number, data: Note) => request.put<unknown, Note>(`/v2/studio/notes/${id}`, data),
  remove: (id: number) => request.delete(`/v2/studio/notes/${id}`),
  summarize: (id: number) =>
    request.post<unknown, Note>(`/v2/studio/notes/${id}/summarize`, null, { timeout: LLM_TIMEOUT }),
}

export function parseTags(raw?: string | null): string[] {
  if (!raw) return []
  try {
    const v = JSON.parse(raw)
    return Array.isArray(v) ? v.filter((t) => typeof t === 'string') : []
  } catch {
    return []
  }
}

export function parseIds(raw?: string | null): number[] {
  if (!raw) return []
  return Array.from(new Set((raw.match(/\d+/g) || []).map(Number)))
}

// ==================== Wiki ====================

export type WikiPageType = 'doc' | 'note' | 'output' | 'link'

export interface WikiSummary {
  id: number
  wikiKey?: string
  name: string
  description?: string
  tags?: string[]
  status?: string
  pageCount: number
  updateTime?: string
}

export interface Wiki {
  id?: number
  name: string
  description?: string
  tags?: string
  status?: string
}

export interface WikiPageNode {
  id: number
  parentId: number
  title: string
  pageType: WikiPageType
  refId?: number
  sortOrder: number
  updateTime?: string
  children: WikiPageNode[]
}

export interface WikiPage {
  id?: number
  wikiId?: number
  parentId?: number
  title?: string
  content?: string
  pageType?: WikiPageType
  refId?: number
  sortOrder?: number
  updateTime?: string
}

export const wikiApi = {
  list: () => request.get<unknown, WikiSummary[]>('/v2/studio/wikis'),
  create: (data: Wiki) => request.post<unknown, Wiki>('/v2/studio/wikis', data),
  update: (id: number, data: Wiki) => request.put<unknown, Wiki>(`/v2/studio/wikis/${id}`, data),
  remove: (id: number) => request.delete(`/v2/studio/wikis/${id}`),
  tree: (id: number) => request.get<unknown, WikiPageNode[]>(`/v2/studio/wikis/${id}/tree`),
  page: (id: number, pageId: number) => request.get<unknown, WikiPage>(`/v2/studio/wikis/${id}/pages/${pageId}`),
  createPage: (id: number, data: WikiPage) => request.post<unknown, WikiPage>(`/v2/studio/wikis/${id}/pages`, data),
  updatePage: (id: number, pageId: number, data: WikiPage) =>
    request.put<unknown, WikiPage>(`/v2/studio/wikis/${id}/pages/${pageId}`, data),
  movePage: (id: number, pageId: number, parentId: number, position?: number) =>
    request.post(`/v2/studio/wikis/${id}/pages/${pageId}/move`, { parentId, position }),
  removePage: (id: number, pageId: number) =>
    request.delete<unknown, { deleted: number }>(`/v2/studio/wikis/${id}/pages/${pageId}`),
}

// ==================== Growth ====================

export interface WeightedItem {
  name: string
  count: number
}

export interface GrowthProfile {
  days: number
  generatedAt: string
  totals: {
    questions: number
    conversations: number
    crafts: number
    craftsCompleted: number
    notes: number
    outputs: number
    agents: number
    skills: number
  }
  activity: { date: string; questions: number; crafts: number }[]
  activeDays: number
  currentStreak: number
  longestStreak: number
  hourDistribution: number[]
  topics: WeightedItem[]
  formats: WeightedItem[]
  knowledgeBases: { kbId: number; name: string; count: number }[]
  quality: {
    likes: number
    dislikes: number
    fallbacks: number
    answers: number
    satisfaction: number | null
    avgCraftRating: number | null
  }
  gaps: { question: string; reason: 'fallback' | 'disliked'; time: string }[]
}

export const growthApi = {
  profile: (days = 30) => request.get<unknown, GrowthProfile>('/v2/studio/growth', { params: { days } }),
  insight: (days = 30) =>
    request.post<unknown, { markdown: string }>('/v2/studio/growth/insight', null, {
      params: { days },
      timeout: LLM_TIMEOUT,
    }),
  syncMemory: (days = 30) =>
    request.post<unknown, { memoryId: string; content: string }>('/v2/studio/growth/sync-memory', null, {
      params: { days },
    }),
}
