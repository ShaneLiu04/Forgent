import request from '@/utils/request'

export interface AlertEvent {
  fingerprint: string
  alertName: string
  status: string
  severity: string
  summary: string
  description: string
  labels: Record<string, string>
  startsAt?: string
  endsAt?: string
  externalURL?: string
  receivedAt?: string
}

export const alertApi = {
  getRecent: (limit = 50): Promise<AlertEvent[]> => request.get('/admin/alerts/recent', { params: { limit } }),

  acknowledge: (fingerprint: string): Promise<void> =>
    request.post(`/admin/alerts/${encodeURIComponent(fingerprint)}/acknowledge`),
}
