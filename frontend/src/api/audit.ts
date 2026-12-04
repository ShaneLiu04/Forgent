import request from '@/utils/request'

export interface AuditMessage {
  id: number
  conversationId: number
  userId: number
  role: string
  contentPreview: string
  sourcesCount: number
  isFallback: number
  feedback: number
  responseTime: number
  createTime: string
}

export interface PageVO<T> {
  total: number
  pages: number
  current: number
  size: number
  records: T[]
}

export const auditApi = {
  queryMessages: (params: Record<string, unknown>): Promise<PageVO<AuditMessage>> =>
    request.get('/admin/audit/messages', { params }),

  exportMessages: (data: { format: 'csv' | 'json'; filters: Record<string, unknown> }): Promise<Blob> =>
    request.post('/admin/audit/export', data, { responseType: 'blob' }),
}
