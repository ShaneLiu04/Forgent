import request from '@/utils/request'

export interface CraftTask {
  craftId: string
  goal: string
  taskType: string
  executionMode: string
  status: string
  output: string
  trace: any[]
  agents: string[]
  tools: string[]
  tokenUsed: number
  elapsedMs: number
  qualityScore: number
  userRating: number
  createTime: string
  completeTime: string
}

export interface CraftStep {
  stepId: string
  name: string
  description: string
  status: 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED' | 'SKIPPED'
  assignedAgent: string
  output: string
  error: string
  startTime: string
  endTime: string
}

export const craftApi = {
  // 流式执行 Craft (SSE)
  // 依赖 HttpOnly Cookie 中的 access_token 进行认证
  streamCraft: async (goal: string, kbIds?: number[]): Promise<EventSource> => {
    const params = new URLSearchParams({ goal })
    if (kbIds && kbIds.length > 0) {
      kbIds.forEach((id) => params.append('kbIds', id.toString()))
    }
    return new EventSource(`/api/craft/stream?${params.toString()}`, { withCredentials: true })
  },

  // 异步执行 Craft
  asyncExecute: (goal: string, kbIds?: number[]): Promise<{ craftId: string }> =>
    request.post('/craft/async', { goal, kbIds }),

  // 恢复暂停的 Craft
  resumeCraft: (craftId: string, response: string): Promise<void> =>
    request.post(`/craft/resume/${craftId}`, { response }),

  // 查询 Craft 状态
  getStatus: (craftId: string): Promise<any> => request.get(`/craft/${craftId}/status`),

  // 获取 Craft 历史列表
  getHistory: (): Promise<CraftTask[]> => request.get('/craft/history'),

  // 提交反馈
  submitFeedback: (craftId: string, rating: number, comment?: string): Promise<void> =>
    request.post(`/craft/${craftId}/feedback`, { rating, comment }),
}
