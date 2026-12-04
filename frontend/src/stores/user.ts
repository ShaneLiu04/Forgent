import { defineStore } from 'pinia'
import { ref, computed } from 'vue'
import { userApi, type LoginParams, type UserInfo } from '@/api/user'

/**
 * 登录态只保存在后端下发的 HttpOnly Cookie 中，前端脚本读不到令牌，XSS 无法窃取。
 * localStorage 里仅保留一个"曾经登录"的提示位，用于路由守卫快速判断；真实登录态以 /user/info 为准。
 */
const SESSION_HINT_KEY = 'agentcraft:session'

export const useUserStore = defineStore('user', () => {
  const sessionHint = ref<boolean>(localStorage.getItem(SESSION_HINT_KEY) === '1')
  const userInfo = ref<UserInfo | null>(null)

  const isLoggedIn = computed(() => sessionHint.value)
  const isAdmin = computed(() => userInfo.value?.role === 'admin')

  function markSession(active: boolean) {
    sessionHint.value = active
    if (active) {
      localStorage.setItem(SESSION_HINT_KEY, '1')
    } else {
      localStorage.removeItem(SESSION_HINT_KEY)
    }
  }

  async function login(params: LoginParams) {
    const result = await userApi.login(params)
    markSession(true)
    await fetchUserInfo()
    return result
  }

  async function fetchUserInfo() {
    const info = await userApi.getUserInfo()
    userInfo.value = info
  }

  function clearSession() {
    userInfo.value = null
    markSession(false)
  }

  async function logout() {
    try {
      await userApi.logout()
    } catch {
      // 服务端令牌可能已失效，本地状态照常清理
    }
    clearSession()
  }

  return { userInfo, isLoggedIn, isAdmin, login, fetchUserInfo, logout, clearSession }
})
