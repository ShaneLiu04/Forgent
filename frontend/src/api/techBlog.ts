import request from '@/utils/request'

export interface CrawlRequest {
  query?: string
  sources: string[]
  maxArticles?: number
  since?: string
  until?: string
  tags?: string[]
  autoTranslate?: boolean
  autoExport?: boolean
}

export interface CrawlTask {
  taskId: string
  status: string
  estimatedDurationSeconds: number
}

export interface Article {
  id: number
  source: string
  sourceDisplayName: string
  titleZh: string
  titleEn: string
  author: string
  publishDate: string
  summaryZh: string
  readingTimeMinutes: number
  tags: string[]
  isRead: boolean
  vectorId: string
  status: string
}

export interface ArticleDetail extends Article {
  originalUrl: string
  contentZh: string
  contentEn: string
  createdAt: string
  readingProgress?: {
    isRead: boolean
    progressPercent: number
    lastPosition: string
    lastReadAt: string
  }
}

export interface ArticleQuery {
  sourceId?: number
  status?: string
  keyword?: string
  since?: string
  until?: string
  tags?: string[]
  sortField?: string
  sortOrder?: 'asc' | 'desc'
  page?: number
  size?: number
}

export interface ReadingProgressRequest {
  isRead?: boolean
  progressPercent?: number
  lastPosition?: string
}

export interface ExportRequest {
  name: string
  sources?: string[]
  tags?: string[]
  since?: string
  until?: string
  includeOriginal?: boolean
  format?: string
}

export interface ExportTask {
  exportId: string
  status: string
  estimatedSeconds: number
}

export interface TagStats {
  tag: string
  count: number
  percentage: number
}

export const techBlogApi = {
  // 触发抓取任务
  crawl: (data: CrawlRequest): Promise<CrawlTask> => request.post('/v2/tech-blog/crawl', data),

  // SSE 进度流
  streamCrawl: (taskId: string): EventSource => {
    return new EventSource(`/api/v2/tech-blog/crawl/${taskId}/stream`)
  },

  // 文章列表
  getArticles: (
    params: ArticleQuery
  ): Promise<{
    total: number
    pages: number
    current: number
    size: number
    records: Article[]
  }> => request.get('/v2/tech-blog/articles', { params }),

  // 文章详情
  getArticle: (id: number): Promise<ArticleDetail> => request.get(`/v2/tech-blog/articles/${id}`),

  // 更新阅读进度
  updateReadProgress: (id: number, data: ReadingProgressRequest): Promise<void> =>
    request.post(`/v2/tech-blog/articles/${id}/read`, data),

  // 导出站点
  export: (data: ExportRequest): Promise<ExportTask> => request.post('/v2/tech-blog/export', data),

  // 下载导出
  downloadExport: (exportId: string): void => {
    window.location.href = `/api/v2/tech-blog/export/${exportId}/download`
  },

  // 标签统计
  getTagStats: (sourceId?: number): Promise<{ totalArticles: number; tagDistribution: TagStats[] }> =>
    request.get('/v2/tech-blog/stats/tags', { params: { sourceId } }),
}
