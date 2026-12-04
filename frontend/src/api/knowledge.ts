import request from '@/utils/request'
import axios from 'axios'

export interface KnowledgeBase {
  id: number
  name: string
  description: string
  category: string
  fileUrl: string
  fileType: string
  fileSize: number
  chunkCount: number
  currentVersionId?: number
  status: 'uploading' | 'processing' | 'ready' | 'failed'
  errorMsg: string
  createTime: string
  updateTime?: string
}

export interface KnowledgeVersion {
  id: number
  kbId: number
  versionNo: number
  versionLabel: string
  fileUrl: string
  fileSize: number
  fileHash: string
  chunkCount: number
  status: 'draft' | 'published' | 'archived' | 'failed'
  changeSummary: string
  effectiveTime: string
  expireTime: string
  createTime: string
}

export interface KnowledgeListParams {
  current?: number
  size?: number
  category?: string
  status?: string
}

export const knowledgeApi = {
  // 上传文档（带进度回调）
  upload: (
    file: File,
    category: string,
    description: string,
    onProgress?: (percent: number) => void
  ): Promise<number> => {
    const formData = new FormData()
    formData.append('file', file)
    formData.append('category', category)
    if (description) formData.append('description', description)

    return axios
      .post('/api/v2/kb/upload', formData, {
        withCredentials: true,
        headers: { 'Content-Type': 'multipart/form-data' },
        onUploadProgress: (e) => {
          if (onProgress && e.total) {
            onProgress(Math.round((e.loaded / e.total) * 100))
          }
        },
      })
      .then((res) => {
        const { code, message, data } = res.data
        if (code === 200) return data
        throw new Error(message)
      })
  },

  list: (params: KnowledgeListParams): Promise<any> => request.get('/v2/kb/list', { params }),

  getById: (id: number): Promise<KnowledgeBase> => request.get(`/v2/kb/${id}`),

  delete: (id: number): Promise<void> => request.delete(`/v2/kb/${id}`),

  reprocess: (id: number): Promise<void> => request.post(`/v2/kb/${id}/reprocess`),

  getCategories: (): Promise<string[]> => request.get('/v2/kb/categories'),

  // 版本管理
  listVersions: (id: number): Promise<KnowledgeVersion[]> => request.get(`/v2/kb/${id}/versions`),

  uploadVersion: (
    id: number,
    file: File,
    versionLabel?: string,
    changeSummary?: string,
    onProgress?: (percent: number) => void
  ): Promise<number> => {
    const formData = new FormData()
    formData.append('file', file)
    if (versionLabel) formData.append('versionLabel', versionLabel)
    if (changeSummary) formData.append('changeSummary', changeSummary)
    return axios
      .post(`/api/v2/kb/${id}/versions`, formData, {
        withCredentials: true,
        headers: { 'Content-Type': 'multipart/form-data' },
        onUploadProgress: (e) => {
          if (onProgress && e.total) {
            onProgress(Math.round((e.loaded / e.total) * 100))
          }
        },
      })
      .then((res) => {
        const { code, message, data } = res.data
        if (code === 200) return data
        throw new Error(message)
      })
  },

  publishVersion: (id: number, versionId: number): Promise<void> =>
    request.post(`/v2/kb/${id}/versions/${versionId}/publish`),

  rollbackVersion: (id: number, versionId: number): Promise<void> =>
    request.post(`/v2/kb/${id}/versions/${versionId}/rollback`),
}
