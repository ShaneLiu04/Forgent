import request from '@/utils/request'

export interface AbExperimentVariant {
  id?: number
  experimentId?: number
  name: string
  weight: number
  modelName?: string
  temperature?: number
  promptTemplate?: string
  ragParamOverrides?: string
  status: 'active' | 'disabled'
  createTime?: string
  updateTime?: string
}

export interface AbExperiment {
  id?: number
  name: string
  type: 'prompt' | 'model' | 'rag_param'
  status: 'draft' | 'running' | 'paused' | 'completed'
  trafficPercent: number
  startTime?: string
  endTime?: string
  createdBy?: number
  createTime?: string
  updateTime?: string
  variants: AbExperimentVariant[]
}

export interface AbExperimentMetrics {
  experimentId: number
  latencyMetrics: Record<number, Record<string, number>>
  feedbackDistribution: Record<number, Record<string, number>>
}

export const experimentApi = {
  listExperiments: (): Promise<AbExperiment[]> => request.get('/admin/ab-experiments'),

  getExperiment: (id: number): Promise<AbExperiment> => request.get(`/admin/ab-experiments/${id}`),

  createExperiment: (data: AbExperiment): Promise<number> => request.post('/admin/ab-experiments', data),

  updateExperiment: (id: number, data: AbExperiment): Promise<void> => request.put(`/admin/ab-experiments/${id}`, data),

  deleteExperiment: (id: number): Promise<void> => request.delete(`/admin/ab-experiments/${id}`),

  startExperiment: (id: number): Promise<void> => request.post(`/admin/ab-experiments/${id}/start`),

  pauseExperiment: (id: number): Promise<void> => request.post(`/admin/ab-experiments/${id}/pause`),

  completeExperiment: (id: number): Promise<void> => request.post(`/admin/ab-experiments/${id}/complete`),

  getMetrics: (id: number): Promise<AbExperimentMetrics> => request.get(`/admin/ab-experiments/${id}/metrics`),
}
