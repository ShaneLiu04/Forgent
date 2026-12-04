import request from '@/utils/request'

export interface LoginParams {
  username: string
  password: string
}

export interface RegisterParams {
  username: string
  password: string
  phone?: string
  nickname?: string
}

export interface LoginResult {
  token: string
  userId: number
  username: string
  nickname: string
  avatar: string
  role: string
}

export interface UserInfo {
  id: number
  username: string
  nickname: string
  phone: string
  email: string
  phoneVerified: number
  emailVerified: number
  avatar: string
  role: string
  preference: string
  status: number
  createTime: string
  lastLogin: string
}

export interface LoginLog {
  id: number
  userId: number
  ip: string
  userAgent: string
  location: string
  status: number
  loginTime: string
}

export interface PageResult<T> {
  records: T[]
  total: number
  size: number
  current: number
  pages: number
}

export const userApi = {
  login: (params: LoginParams): Promise<LoginResult> => request.post('/user/login', params),

  logout: (): Promise<void> => request.post('/user/logout'),

  register: (params: RegisterParams): Promise<void> => request.post('/user/register', params),

  getUserInfo: (): Promise<UserInfo> => request.get('/user/info'),

  updateUserInfo: (params: Partial<UserInfo>): Promise<void> => request.put('/user/info', params),

  updatePreferenceProfile: (profile: string): Promise<void> =>
    request.put('/user/preference', profile, {
      headers: { 'Content-Type': 'text/plain' },
    }),

  listUsers: (params: { current: number; size: number; keyword?: string }): Promise<any> =>
    request.get('/user/list', { params }),

  updateUserStatus: (userId: number, status: number): Promise<void> =>
    request.put(`/user/${userId}/status`, null, { params: { status } }),

  updateUserRole: (userId: number, role: string): Promise<void> =>
    request.put(`/user/${userId}/role`, null, { params: { role } }),

  changePassword: (params: { oldPassword: string; newPassword: string }): Promise<void> =>
    request.put('/user/password', params),

  uploadAvatar: (file: File): Promise<string> => {
    const form = new FormData()
    form.append('file', file)
    return request.post('/user/avatar', form, {
      headers: { 'Content-Type': 'multipart/form-data' },
    })
  },

  sendBindCode: (target: string, type: 'phone' | 'email'): Promise<void> =>
    request.post('/user/bind-code', { target, type }),

  bindPhone: (params: { phone: string; code: string }): Promise<void> => request.post('/user/bind-phone', params),

  bindEmail: (params: { email: string; code: string }): Promise<void> => request.post('/user/bind-email', params),

  listLoginLogs: (params: { current?: number; size?: number }): Promise<PageResult<LoginLog>> =>
    request.get('/user/login-logs', { params }),

  sendResetCode: (username: string): Promise<void> => request.post('/user/forgot-password/send-code', { username }),

  resetPassword: (params: { username: string; code: string; newPassword: string }): Promise<void> =>
    request.post('/user/forgot-password/reset', params),
}
