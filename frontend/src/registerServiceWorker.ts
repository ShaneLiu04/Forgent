import { Workbox } from 'workbox-window'

/**
 * 注册 Service Worker
 * 使用 workbox-window 提供更新提示和优雅降级
 */
export function registerServiceWorker(): void {
  if ('serviceWorker' in navigator) {
    const wb = new Workbox('/sw.js')

    // 监听 waiting 事件 — 有新版本等待激活
    wb.addEventListener('waiting', () => {
      // 提示用户刷新以更新
      if (confirm('发现新版本，是否立即刷新更新？')) {
        wb.messageSkipWaiting()
      }
    })

    // 监听 controlling 事件 — 更新完成
    wb.addEventListener('controlling', () => {
      console.log('[PWA] Service Worker 已更新并控制页面')
    })

    // 监听 activated 事件
    wb.addEventListener('activated', (event) => {
      if (event.isUpdate) {
        console.log('[PWA] Service Worker 已更新')
      } else {
        console.log('[PWA] Service Worker 首次激活')
      }
    })

    // 注册 Service Worker
    wb.register()
      .then((registration) => {
        console.log('[PWA] Service Worker 注册成功:', registration?.scope)
      })
      .catch((error) => {
        console.error('[PWA] Service Worker 注册失败:', error)
        // 兜底：使用原生 navigator.serviceWorker.register
        fallbackRegister()
      })
  } else {
    console.warn('[PWA] 当前浏览器不支持 Service Worker')
  }
}

/**
 * 兜底注册方式：使用原生 Service Worker API
 */
function fallbackRegister(): void {
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker
      .register('/sw.js')
      .then((registration) => {
        console.log('[PWA] Fallback Service Worker 注册成功:', registration.scope)
      })
      .catch((error) => {
        console.error('[PWA] Fallback Service Worker 注册失败:', error)
      })
  }
}

export default registerServiceWorker
