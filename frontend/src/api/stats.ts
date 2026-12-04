import request from '@/utils/request'

export interface DashboardData {
  totalUsers: number
  totalConversations: number
  totalMessages: number
  totalKnowledge: number
  periodMessages: number
  trends: {
    totalMessages: number
    totalKnowledge: number
    totalUsers: number
    periodMessages: number
  }
  dailyTrend: Array<{ date: string; count: number }>
  categoryDistribution: Array<{ name: string; value: number }>
  fallbackStats: { total: number; fallback: number; normal: number; fallbackRate: string }
  feedbackStats: { useful: number; useless: number; satisfactionRate: string }
  hotKeywords: Array<{ name: string; value: number }>
  toolDistribution: Array<{ name: string; value: number; percentage: number; status: string }>
  hotKb: Array<{ kbId: number; kbName: string; queryCount: number; status: string }>
}

export const statsApi = {
  getDashboard: (timeRange = 'week'): Promise<DashboardData> =>
    request.get('/v2/stats/overview', { params: { timeRange } }),
}
