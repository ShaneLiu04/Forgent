import { ref, onMounted, onUnmounted } from 'vue'

/**
 * 网络状态 Composable
 * 使用 navigator.onLine 和 online/offline 事件监听网络状态
 */
export function useNetworkStatus() {
  const isOnline = ref(navigator.onLine)
  const isOffline = ref(!navigator.onLine)

  function handleOnline() {
    isOnline.value = true
    isOffline.value = false
    console.log('[Network] 网络已恢复')
  }

  function handleOffline() {
    isOnline.value = false
    isOffline.value = true
    console.log('[Network] 网络已断开')
  }

  onMounted(() => {
    window.addEventListener('online', handleOnline)
    window.addEventListener('offline', handleOffline)
  })

  onUnmounted(() => {
    window.removeEventListener('online', handleOnline)
    window.removeEventListener('offline', handleOffline)
  })

  return {
    isOnline,
    isOffline,
  }
}

export default useNetworkStatus
