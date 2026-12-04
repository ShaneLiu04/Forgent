import request from '@/utils/request'

export interface RagEvalDataset {
  id: number
  name: string
  description: string
  status: string
  createTime: string
}

export interface RagEvalQuestion {
  id: number
  query: string
  expectedAnswer?: string
  expectedChunkIds?: string[]
  relevantKbIds?: number[]
}

export interface RagEvalMetrics {
  recallAtK?: number[]
  mrr?: number
  answerRelevance?: number
  faithfulness?: number
  contextPrecision?: number
  averageLatencyMs?: number
}

export interface RagEvalRun {
  runId: string
  datasetId: number
  status: string
  totalQuestions: number
  completedQuestions: number
  metrics?: RagEvalMetrics
  createTime: string
}

export interface RagEvalResult {
  questionId: number
  query: string
  generatedAnswer: string
  retrievedChunkIds: string[]
  metrics: Record<string, number | string>
}

export interface PageVO<T> {
  total: number
  pages: number
  current: number
  size: number
  records: T[]
}

export const ragEvalApi = {
  listDatasets: (): Promise<RagEvalDataset[]> => request.get('/admin/rag-eval/datasets'),

  createDataset: (data: { name: string; description?: string }): Promise<number> =>
    request.post('/admin/rag-eval/datasets', data),

  getDataset: (id: number): Promise<{ dataset: RagEvalDataset; questions: RagEvalQuestion[] }> =>
    request.get(`/admin/rag-eval/datasets/${id}`),

  addQuestions: (id: number, data: { questions: Partial<RagEvalQuestion>[] }): Promise<void> =>
    request.post(`/admin/rag-eval/datasets/${id}/questions`, data),

  listRuns: (): Promise<RagEvalRun[]> => request.get('/admin/rag-eval/runs'),

  startRun: (data: { datasetId: number; configOverrides?: Record<string, string> }): Promise<string> =>
    request.post('/admin/rag-eval/runs', data),

  getRun: (runId: string): Promise<RagEvalRun> => request.get(`/admin/rag-eval/runs/${runId}`),

  getRunResults: (runId: string, params?: Record<string, unknown>): Promise<PageVO<RagEvalResult>> =>
    request.get(`/admin/rag-eval/runs/${runId}/results`, { params }),

  exportRun: (runId: string, format = 'csv'): string => `/api/admin/rag-eval/runs/${runId}/export?format=${format}`,
}
