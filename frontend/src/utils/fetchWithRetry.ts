/**
 * 待重试请求队列项
 */
interface QueuedRequest {
  url: string
  options: RequestInit
  resolve: (value: Response) => void
  reject: (reason: Error) => void
  retryCount: number
  timestamp: number
}

// 请求队列（离线时暂存的请求）
const requestQueue: QueuedRequest[] = []

// 是否正在处理队列
let isProcessingQueue = false

// 最大重试次数
const MAX_RETRIES = 3

// 初始退避延迟（毫秒）
const BASE_DELAY = 1000

// 最大退避延迟（毫秒）
const MAX_DELAY = 10000

/**
 * 计算指数退避延迟
 * @param retryCount 当前重试次数
 * @returns 延迟毫秒数
 */
function getBackoffDelay(retryCount: number): number {
  const delay = Math.min(BASE_DELAY * Math.pow(2, retryCount), MAX_DELAY)
  // 添加随机抖动，避免请求风暴
  return delay + Math.random() * 1000
}

/**
 * 延迟函数
 * @param ms 毫秒数
 */
function delay(ms: number): Promise<void> {
  return new Promise((resolve) => setTimeout(resolve, ms))
}

/**
 * 将请求加入队列，等待网络恢复后发送
 * @param url 请求 URL
 * @param options 请求选项
 * @returns Promise<Response>
 */
function enqueueRequest(url: string, options: RequestInit): Promise<Response> {
  return new Promise((resolve, reject) => {
    requestQueue.push({
      url,
      options,
      resolve,
      reject,
      retryCount: 0,
      timestamp: Date.now(),
    })
    console.log(`[FetchRetry] 请求已加入离线队列: ${url}`)
  })
}

/**
 * 处理离线队列中的请求
 */
async function processQueue(): Promise<void> {
  if (isProcessingQueue || requestQueue.length === 0) {
    return
  }

  isProcessingQueue = true
  console.log(`[FetchRetry] 开始处理离线队列，共 ${requestQueue.length} 个请求`)

  while (requestQueue.length > 0) {
    const request = requestQueue.shift()
    if (!request) continue

    try {
      const response = await fetch(request.url, request.options)
      request.resolve(response)
    } catch (error) {
      request.reject(error as Error)
    }
  }

  isProcessingQueue = false
  console.log('[FetchRetry] 离线队列处理完成')
}

/**
 * 监听网络恢复事件，自动处理队列
 */
function setupOnlineListener(): void {
  window.addEventListener('online', () => {
    console.log('[FetchRetry] 网络恢复，开始处理队列')
    processQueue()
  })
}

// 初始化监听器
setupOnlineListener()

/**
 * 带重试机制的 fetch 封装
 * - 在线时：失败则指数退避重试
 * - 离线时：将请求加入队列，网络恢复后自动发送
 * @param url 请求 URL
 * @param options fetch 选项
 * @returns Promise<Response>
 */
export async function fetchWithRetry(
  url: string,
  options: RequestInit = {}
): Promise<Response> {
  // 如果离线，将请求加入队列
  if (!navigator.onLine) {
    return enqueueRequest(url, options)
  }

  let lastError: Error | null = null

  for (let attempt = 0; attempt <= MAX_RETRIES; attempt++) {
    try {
      const response = await fetch(url, options)

      // 如果响应状态为 5xx，视为可重试错误
      if (response.status >= 500 && response.status < 600) {
        throw new Error(`服务器错误: ${response.status}`)
      }

      return response
    } catch (error) {
      lastError = error as Error

      // 最后一次尝试，不再重试
      if (attempt === MAX_RETRIES) {
        break
      }

      // 检查是否离线
      if (!navigator.onLine) {
        console.log(`[FetchRetry] 请求期间离线，加入队列: ${url}`)
        return enqueueRequest(url, options)
      }

      const backoffDelay = getBackoffDelay(attempt)
      console.log(`[FetchRetry] 请求失败，${backoffDelay}ms 后第 ${attempt + 1} 次重试: ${url}`)
      await delay(backoffDelay)
    }
  }

  // 所有重试都失败
  throw lastError || new Error(`请求失败: ${url}`)
}

/**
 * 获取当前队列长度
 */
export function getQueueLength(): number {
  return requestQueue.length
}

/**
 * 清空请求队列
 */
export function clearQueue(): void {
  requestQueue.length = 0
  console.log('[FetchRetry] 请求队列已清空')
}

export default fetchWithRetry
