<template>
  <div class="shell" :class="{ collapsed: isCollapsed }">
    <aside class="sidebar">
      <div class="sidebar-head">
        <router-link to="/chat" class="brand" aria-label="Forgent 首页">
          <ForgentLogo :size="26" />
          <span v-if="!isCollapsed" class="brand-name">Forgent</span>
        </router-link>
        <button v-if="!isCollapsed" class="icon-btn" title="收起侧栏" aria-label="收起侧栏" @click="isCollapsed = true">
          <el-icon size="16"><Fold /></el-icon>
        </button>
      </div>

      <button class="search-trigger" :title="isCollapsed ? '搜索 (Ctrl K)' : undefined" @click="paletteOpen = true">
        <el-icon size="15"><Search /></el-icon>
        <template v-if="!isCollapsed">
          <span class="search-label">搜索或跳转</span>
          <span class="kbd">{{ modKey }}K</span>
        </template>
      </button>

      <nav class="nav" aria-label="主导航">
        <section v-for="group in visibleGroups" :key="group.label" class="nav-group">
          <div v-if="!isCollapsed" class="nav-group-label">{{ group.label }}</div>
          <div v-else class="nav-group-rule"></div>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{ active: activeItem?.path === item.path }"
            :title="isCollapsed ? item.label : undefined"
          >
            <el-icon class="nav-icon" size="16"><component :is="item.icon" /></el-icon>
            <span v-if="!isCollapsed" class="nav-label">{{ item.label }}</span>
          </router-link>
        </section>
      </nav>

      <div class="sidebar-foot">
        <button
          v-if="isCollapsed"
          class="icon-btn expand-btn"
          title="展开侧栏"
          aria-label="展开侧栏"
          @click="isCollapsed = false"
        >
          <el-icon size="16"><Expand /></el-icon>
        </button>
        <el-dropdown trigger="click" placement="top-start" popper-class="account-menu" @command="handleCommand">
          <button class="account" :class="{ compact: isCollapsed }">
            <el-avatar :size="28" :src="userStore.userInfo?.avatar" class="account-avatar">
              {{ initial }}
            </el-avatar>
            <span v-if="!isCollapsed" class="account-meta">
              <span class="account-name">{{ displayName }}</span>
              <span class="account-role">{{ userStore.isAdmin ? '管理员' : '成员' }}</span>
            </span>
            <el-icon v-if="!isCollapsed" class="account-chevron" size="12"><ArrowUp /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="profile"
                ><el-icon><User /></el-icon>个人中心</el-dropdown-item
              >
              <el-dropdown-item command="theme">
                <el-icon><component :is="themeStore.isDark ? 'Sunny' : 'Moon'" /></el-icon>
                {{ themeStore.isDark ? '浅色外观' : '深色外观' }}
              </el-dropdown-item>
              <el-dropdown-item command="logout" divided>
                <el-icon><SwitchButton /></el-icon>退出登录
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>
    </aside>

    <main class="main">
      <header class="topbar">
        <div class="crumbs">
          <span v-if="activeItem" class="crumb-group">{{ activeItem.group }}</span>
          <el-icon v-if="activeItem" class="crumb-sep" size="12"><ArrowRight /></el-icon>
          <span class="crumb-current">{{ currentTitle }}</span>
        </div>
        <div class="topbar-actions">
          <span v-if="isDemo" class="demo-badge" title="当前为演示模式：所有数据均为本地模拟，不连接后端"
            >演示数据</span
          >
          <span class="health" :class="healthState">
            <span class="health-dot"></span>
            {{ healthLabel }}
          </span>
          <button
            class="icon-btn"
            :title="themeStore.isDark ? '切换到浅色' : '切换到深色'"
            :aria-label="themeStore.isDark ? '切换到浅色' : '切换到深色'"
            @click="themeStore.toggleDark"
          >
            <el-icon size="16"><component :is="themeStore.isDark ? 'Sunny' : 'Moon'" /></el-icon>
          </button>
        </div>
      </header>

      <div class="page-body">
        <router-view v-slot="{ Component }">
          <transition name="page" mode="out-in">
            <component :is="Component" :key="$route.meta.stableKey ? String($route.name) : $route.path" />
          </transition>
        </router-view>
      </div>
    </main>

    <CommandPalette v-model:open="paletteOpen" :items="paletteItems" />
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useUserStore } from '@/stores/user'
import { useThemeStore } from '@/stores/theme'
import ForgentLogo from '@/components/brand/ForgentLogo.vue'
import CommandPalette, { type PaletteItem } from '@/components/shell/CommandPalette.vue'
import { findNav, navGroups } from './navigation'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const themeStore = useThemeStore()

const COLLAPSE_KEY = 'forgent:sidebar-collapsed'
const isCollapsed = ref(localStorage.getItem(COLLAPSE_KEY) === '1')
watch(isCollapsed, (v) => localStorage.setItem(COLLAPSE_KEY, v ? '1' : '0'))

const paletteOpen = ref(false)
const isDemo = import.meta.env.VITE_DEMO === 'true'
const modKey = /Mac|iPhone|iPad/.test(navigator.platform) ? '⌘' : 'Ctrl '

const visibleGroups = computed(() =>
  navGroups
    .map((g) => ({ ...g, items: g.items.filter((i) => !i.requiresAdmin || userStore.isAdmin) }))
    .filter((g) => g.items.length)
)

const activeItem = computed(() => findNav(route.path))
const currentTitle = computed(() => activeItem.value?.label || (route.meta.title as string) || 'Forgent')

const displayName = computed(() => userStore.userInfo?.nickname || userStore.userInfo?.username || '用户')
const initial = computed(() => displayName.value.charAt(0).toUpperCase())

// 健康状态：轻量探测后端，不可达时如实显示
const healthState = ref<'ok' | 'down' | 'pending'>('pending')
const healthLabel = computed(() => ({ ok: '服务正常', down: '服务不可达', pending: '检测中' })[healthState.value])
let healthTimer: number | undefined
async function probeHealth() {
  try {
    const res = await fetch('/api/actuator/health', { credentials: 'include' })
    healthState.value = res.ok ? 'ok' : 'down'
  } catch {
    healthState.value = 'down'
  }
}

const paletteItems = computed<PaletteItem[]>(() => [
  {
    id: 'action:new-chat',
    label: '新建对话',
    icon: 'EditPen',
    section: '快捷操作',
    keywords: 'new chat 新对话',
    action: () => router.push({ path: '/chat', query: { new: Date.now().toString() } }),
  },
  {
    id: 'action:theme',
    label: themeStore.isDark ? '切换到浅色外观' : '切换到深色外观',
    icon: themeStore.isDark ? 'Sunny' : 'Moon',
    section: '快捷操作',
    keywords: 'theme dark light 主题 外观',
    action: () => themeStore.toggleDark(),
  },
  {
    id: 'action:sidebar',
    label: isCollapsed.value ? '展开侧栏' : '收起侧栏',
    icon: isCollapsed.value ? 'Expand' : 'Fold',
    section: '快捷操作',
    keywords: 'sidebar 侧栏',
    action: () => (isCollapsed.value = !isCollapsed.value),
  },
  ...visibleGroups.value.flatMap((g) =>
    g.items.map((item) => ({
      id: `nav:${item.path}`,
      label: item.label,
      icon: item.icon,
      section: `前往 · ${g.label}`,
      hint: item.path,
      keywords: item.keywords,
      action: () => router.push(item.path),
    }))
  ),
  {
    id: 'nav:/profile',
    label: '个人中心',
    icon: 'User',
    section: '账户',
    hint: '/profile',
    keywords: 'profile 个人 设置',
    action: () => router.push('/profile'),
  },
  {
    id: 'action:logout',
    label: '退出登录',
    icon: 'SwitchButton',
    section: '账户',
    keywords: 'logout sign out 退出',
    action: () => handleLogout(),
  },
])

function onKeydown(e: KeyboardEvent) {
  if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
    e.preventDefault()
    paletteOpen.value = !paletteOpen.value
  }
}

onMounted(() => {
  window.addEventListener('keydown', onKeydown)
  probeHealth()
  healthTimer = window.setInterval(probeHealth, 60_000)
})
onBeforeUnmount(() => {
  window.removeEventListener('keydown', onKeydown)
  window.clearInterval(healthTimer)
})

function handleCommand(command: string) {
  if (command === 'profile') router.push('/profile')
  else if (command === 'theme') themeStore.toggleDark()
  else if (command === 'logout') handleLogout()
}

async function handleLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录才能继续使用。', '退出登录', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  await userStore.logout()
  router.push('/login')
}
</script>

<style scoped>
.shell {
  position: relative;
  z-index: 1;
  display: flex;
  height: 100vh;
  overflow: hidden;
}

/* ───────────── Sidebar ───────────── */
.sidebar {
  width: var(--sidebar-width);
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px 10px 10px;
  background: color-mix(in srgb, var(--bg-deep) 82%, transparent);
  -webkit-backdrop-filter: var(--material-blur);
  backdrop-filter: var(--material-blur);
  border-right: 1px solid var(--hairline);
  transition: width 0.32s var(--ease-spring);
}

.collapsed .sidebar {
  width: var(--sidebar-collapsed);
  align-items: center;
}

.sidebar-head {
  height: 40px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 4px 0 6px;
}

.brand {
  display: flex;
  align-items: center;
  gap: 9px;
  text-decoration: none;
  color: var(--text-primary);
}

.brand-name {
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 680;
  letter-spacing: -0.03em;
}

.icon-btn {
  width: 30px;
  height: 30px;
  display: grid;
  place-items: center;
  border: none;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-tertiary);
  cursor: pointer;
  transition:
    background-color var(--transition-fast),
    color var(--transition-fast);
}

.icon-btn:hover {
  background: var(--bg-hover);
  color: var(--text-primary);
}

.search-trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 34px;
  margin: 4px 0 6px;
  padding: 0 8px 0 10px;
  border: 1px solid var(--glass-border);
  border-radius: var(--radius-sm);
  background: var(--glass-bg);
  color: var(--text-tertiary);
  font: inherit;
  font-size: 13px;
  cursor: pointer;
  transition:
    border-color var(--transition-fast),
    color var(--transition-fast);
}

.search-trigger:hover {
  border-color: var(--glass-border-bright);
  color: var(--text-secondary);
}

.collapsed .search-trigger {
  width: 38px;
  justify-content: center;
  padding: 0;
}

.search-label {
  flex: 1;
  text-align: left;
}

.nav {
  flex: 1;
  overflow-y: auto;
  overflow-x: hidden;
  margin: 0 -4px;
  padding: 0 4px;
}

.collapsed .nav {
  width: 100%;
}

.nav-group + .nav-group {
  margin-top: 12px;
}

.nav-group-label {
  padding: 4px 10px 4px;
  font-size: 11.5px;
  font-weight: 500;
  color: var(--text-quaternary);
}

.nav-group-rule {
  height: 1px;
  margin: 4px 12px 8px;
  background: var(--hairline);
}

.nav-group:first-child .nav-group-rule {
  display: none;
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  height: 32px;
  margin: 1px 0;
  padding: 0 10px;
  border-radius: var(--radius-sm);
  color: var(--text-secondary);
  text-decoration: none;
  font-size: 13.5px;
  font-weight: 500;
  white-space: nowrap;
  transition:
    background-color var(--transition-fast),
    color var(--transition-fast);
}

.collapsed .nav-item {
  justify-content: center;
  padding: 0;
  width: 40px;
  margin: 2px auto;
}

.nav-item:hover {
  background: var(--bg-hover);
  color: var(--text-primary);
}

.nav-item.active {
  background: var(--glass-bg-active);
  color: var(--text-primary);
  box-shadow: inset 0 0 0 1px var(--hairline);
}

.nav-item.active .nav-icon {
  color: var(--accent);
}

.nav-icon {
  color: var(--text-tertiary);
  flex-shrink: 0;
  transition: color var(--transition-fast);
}

.nav-item:hover .nav-icon {
  color: var(--text-secondary);
}

.nav-label {
  overflow: hidden;
  text-overflow: ellipsis;
}

.sidebar-foot {
  display: flex;
  flex-direction: column;
  align-items: stretch;
  gap: 6px;
  padding-top: 8px;
  border-top: 1px solid var(--hairline);
}

.collapsed .sidebar-foot {
  align-items: center;
}

.expand-btn {
  margin: 0 auto;
}

.account {
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px;
  border: none;
  border-radius: var(--radius-md);
  background: transparent;
  color: var(--text-primary);
  font: inherit;
  text-align: left;
  cursor: pointer;
  transition: background-color var(--transition-fast);
}

.account:hover {
  background: var(--bg-hover);
}

.account.compact {
  width: auto;
}

.account-avatar {
  flex-shrink: 0;
  font-size: 12px;
  font-weight: 600;
  background: var(--brand-gradient) !important;
  color: #fff !important;
}

.account-meta {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  line-height: 1.25;
}

.account-name {
  font-size: 13px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.account-role {
  font-size: 11.5px;
  color: var(--text-tertiary);
}

.account-chevron {
  color: var(--text-tertiary);
}

/* ───────────── Main ───────────── */
.main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
}

.topbar {
  height: var(--header-height);
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 16px 0 24px;
  border-bottom: 1px solid var(--hairline);
  background: color-mix(in srgb, var(--bg-void) 72%, transparent);
  -webkit-backdrop-filter: var(--material-blur);
  backdrop-filter: var(--material-blur);
}

.crumbs {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13.5px;
  min-width: 0;
}

.crumb-group {
  color: var(--text-tertiary);
}

.crumb-sep {
  color: var(--text-quaternary);
}

.crumb-current {
  color: var(--text-primary);
  font-weight: 600;
}

.topbar-actions {
  display: flex;
  align-items: center;
  gap: 6px;
}

.demo-badge {
  height: 22px;
  padding: 0 8px;
  display: inline-flex;
  align-items: center;
  border-radius: var(--radius-xs);
  background: var(--accent-soft);
  color: var(--accent);
  font-size: 11.5px;
  font-weight: 600;
}

.health {
  display: inline-flex;
  align-items: center;
  gap: 7px;
  height: 26px;
  padding: 0 10px;
  margin-right: 4px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--hairline);
  font-size: 12px;
  color: var(--text-secondary);
}

.health-dot {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--text-quaternary);
}

.health.ok .health-dot {
  background: var(--success);
  box-shadow: 0 0 0 3px var(--success-soft);
}

.health.down .health-dot {
  background: var(--danger);
  box-shadow: 0 0 0 3px var(--danger-soft);
}

.page-body {
  flex: 1;
  min-height: 0;
  overflow: hidden;
  position: relative;
}

.page-body > :deep(*) {
  height: 100%;
}

.page-enter-active,
.page-leave-active {
  transition:
    opacity 0.18s var(--ease-out),
    transform 0.24s var(--ease-spring);
}

.page-enter-from {
  opacity: 0;
  transform: translateY(6px);
}

.page-leave-to {
  opacity: 0;
}

@media (max-width: 900px) {
  .shell:not(.collapsed) .sidebar {
    position: absolute;
    inset: 0 auto 0 0;
    z-index: 20;
    box-shadow: var(--shadow-lg);
  }
}
</style>
