import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElMessage } from 'element-plus'
import 'element-plus/dist/index.css'

import CountUp from 'vue-countup-v3'
import App from './App.vue'
import router from './router'
import { registerServiceWorker } from './registerServiceWorker'
import { elementPlusIcons } from './icons'

import './styles/forgent.css'

const app = createApp(App)
app.component('CountUp', CountUp)

// 按需注册实际使用到的 Element Plus 图标，避免打包整个图标库
for (const [key, component] of Object.entries(elementPlusIcons)) {
  app.component(key, component)
}

// 全局 Vue 错误处理：未捕获的组件渲染/事件错误
app.config.errorHandler = (err, instance, info) => {
  console.error('[GlobalErrorHandler] Vue error:', err, info, instance)
  ElMessage.error('页面出现错误，请刷新重试')
}

// 全局未处理 Promise 拒绝
window.addEventListener('unhandledrejection', (event) => {
  console.error('[GlobalErrorHandler] Unhandled promise rejection:', event.reason)
  ElMessage.error('异步操作失败，请稍后重试')
})

// 全局 JS 运行时错误
window.addEventListener('error', (event) => {
  console.error('[GlobalErrorHandler] Runtime error:', event.error)
})

async function bootstrap() {
  // 演示模式只在 `vite --mode demo` 下加载，生产构建中这段代码与演示数据都会被摇树移除
  if (import.meta.env.VITE_DEMO === 'true') {
    const { installDemo } = await import('./demo/install')
    installDemo()
  }

  app.use(createPinia())
  app.use(router)
  app.mount('#app')

  if (import.meta.env.VITE_DEMO !== 'true') {
    registerServiceWorker()
  }
}

bootstrap()
