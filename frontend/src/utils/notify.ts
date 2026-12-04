import { ElNotification } from 'element-plus'
import router from '@/router'

/** 保存成功提示，点击跳转到目标页面 */
export function notifySaved(title: string, to: string) {
  const n = ElNotification({
    type: 'success',
    title,
    message: '点击查看',
    duration: 4000,
    onClick: () => {
      router.push(to)
      n.close()
    },
  })
}
