import { defineStore } from 'pinia'
import { useDark, useToggle, usePreferredDark } from '@vueuse/core'
import { ref, watch } from 'vue'

export const useThemeStore = defineStore('theme', () => {
  // 优先跟随系统，但可被用户显式覆盖
  const preferredDark = usePreferredDark()
  const stored = localStorage.getItem('agentcraft-theme')
  const initialDark = stored ? stored === 'dark' : preferredDark.value

  const isDark = ref(initialDark)

  const applyTheme = (dark: boolean) => {
    const html = document.documentElement
    if (dark) {
      html.classList.add('dark')
      html.classList.remove('light')
    } else {
      html.classList.add('light')
      html.classList.remove('dark')
    }
    localStorage.setItem('agentcraft-theme', dark ? 'dark' : 'light')
  }

  applyTheme(isDark.value)

  const toggleDark = () => {
    isDark.value = !isDark.value
    applyTheme(isDark.value)
  }

  const setDark = (dark: boolean) => {
    isDark.value = dark
    applyTheme(dark)
  }

  // 与 useDark 同步（用于 EP 的 dark 类）
  const isDarkUse = useDark({
    storageKey: null,
    valueDark: 'dark',
    valueLight: 'light',
  })

  watch(
    isDark,
    (dark) => {
      isDarkUse.value = dark
    },
    { immediate: true }
  )

  return {
    isDark,
    toggleDark,
    setDark,
  }
})
