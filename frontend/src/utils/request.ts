import axios, { type AxiosResponse } from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'

const SESSION_HINT_KEY = 'agentcraft:session'

/**
 * 认证依赖后端下发的 HttpOnly Cookie（access_token），浏览器同源请求自动携带，
 * 前端不再读取或注入令牌。
 */
const request = axios.create({
  baseURL: '/api',
  timeout: 30000,
  withCredentials: true,
  headers: { 'Content-Type': 'application/json' },
})

function handleUnauthorized() {
  localStorage.removeItem(SESSION_HINT_KEY)
  if (router.currentRoute.value.path !== '/login') {
    router.push(`/login?redirect=${encodeURIComponent(router.currentRoute.value.fullPath)}`)
  }
}

request.interceptors.response.use(
  (response: AxiosResponse) => {
    const { code, message, data } = response.data
    if (code === 200) {
      return data
    }
    if (code === 401) {
      handleUnauthorized()
      return Promise.reject(new Error(message))
    }
    ElMessage.error(message || '请求失败')
    return Promise.reject(new Error(message))
  },
  (error) => {
    if (error.response?.status === 401) {
      handleUnauthorized()
    }
    const msg = error.response?.data?.message || error.message || '网络错误'
    ElMessage.error(msg)
    return Promise.reject(error)
  }
)

export default request
