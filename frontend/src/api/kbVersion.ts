import request from '@/utils/request'

export interface KbVersion {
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
  creator?: string
  effectiveTime: string
  expireTime: string
  createTime: string
}

export interface VersionListResult {
  records: KbVersion[]
  total: number
  current: number
  size: number
}

export interface DiffLine {
  type: 'add' | 'remove' | 'equal' | 'change'
  oldLineNo?: number
  newLineNo?: number
  content: string
}

export interface VersionDiffResult {
  oldVersion: KbVersion
  newVersion: KbVersion
  diffLines: DiffLine[]
}

export const kbVersionApi = {
  /** 获取版本列表（分页） */
  getVersions: (kbId: number, page: number, size: number, status?: string): Promise<VersionListResult> =>
    request.get(`/v2/kb/${kbId}/versions`, { params: { current: page, size, status: status || undefined } }),

  /** 发布版本 */
  publishVersion: (kbId: number, versionId: number): Promise<void> =>
    request.post(`/v2/kb/${kbId}/versions/${versionId}/publish`),

  /** 回滚版本 */
  rollbackVersion: (kbId: number, versionId: number): Promise<void> =>
    request.post(`/v2/kb/${kbId}/versions/${versionId}/rollback`),

  /** 获取版本差异 */
  getVersionDiff: (kbId: number, fromVersionId: number, toVersionId: number): Promise<VersionDiffResult> =>
    request.get(`/v2/kb/${kbId}/versions/diff`, { params: { from: fromVersionId, to: toVersionId } }),

  /** 获取版本详情 */
  getVersionDetail: (kbId: number, versionId: number): Promise<KbVersion> =>
    request.get(`/v2/kb/${kbId}/versions/${versionId}`),
}
