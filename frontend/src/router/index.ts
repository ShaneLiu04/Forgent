import { createRouter, createWebHistory } from 'vue-router'
import { useUserStore } from '@/stores/user'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    // 登录页
    {
      path: '/login',
      name: 'Login',
      component: () => import('@/views/auth/LoginView.vue'),
      meta: { requiresAuth: false },
    },
    // 注册页
    {
      path: '/register',
      name: 'Register',
      component: () => import('@/views/auth/RegisterView.vue'),
      meta: { requiresAuth: false },
    },
    // 找回密码
    {
      path: '/forgot-password',
      name: 'ForgotPassword',
      component: () => import('@/views/auth/ForgotPasswordView.vue'),
      meta: { requiresAuth: false },
    },
    // 主布局（需要认证）
    {
      path: '/',
      component: () => import('@/layout/MainLayout.vue'),
      meta: { requiresAuth: true },
      children: [
        {
          path: '',
          redirect: '/chat',
        },
        // 智能问答（兼容模式）
        {
          path: 'chat',
          name: 'Chat',
          component: () => import('@/views/chat/ChatView.vue'),
          meta: { title: '智能问答', icon: 'ChatDotRound' },
        },
        {
          path: 'chat/:id',
          name: 'ChatDetail',
          component: () => import('@/views/chat/ChatView.vue'),
          meta: { title: '智能问答', icon: 'ChatDotRound' },
        },
        // 任务指挥中心（CommandCenter - 新架构）
        {
          path: 'command',
          name: 'CommandCenter',
          component: () => import('@/views/command/CommandCenter.vue'),
          meta: { title: '任务指挥中心', icon: 'Operation' },
        },
        {
          path: 'command/:craftId',
          name: 'CommandCenterDetail',
          component: () => import('@/views/command/CommandCenter.vue'),
          meta: { title: '任务指挥中心', icon: 'Operation' },
        },
        // 知识库管理
        {
          path: 'knowledge',
          name: 'Knowledge',
          component: () => import('@/views/knowledge/KnowledgeView.vue'),
          meta: { title: '知识库', icon: 'FolderOpened', requiresAdmin: true },
        },
        // 知识库版本管理
        {
          path: 'knowledge/:kbId/versions',
          name: 'KbVersions',
          component: () => import('@/views/knowledge/KbVersionView.vue'),
          meta: { title: '版本管理', icon: 'DocumentCopy', requiresAdmin: true },
        },
        // MCP 控制台
        {
          path: 'mcp',
          name: 'Mcp',
          component: () => import('@/views/mcp/McpView.vue'),
          meta: { title: 'MCP 控制台', icon: 'Grid', requiresAdmin: true },
        },
        // 数据统计
        {
          path: 'dashboard',
          name: 'Dashboard',
          component: () => import('@/views/dashboard/DashboardView.vue'),
          meta: { title: '数据大屏', icon: 'DataAnalysis', requiresAdmin: true },
        },
        // 用户管理
        {
          path: 'users',
          name: 'Users',
          component: () => import('@/views/user/UserManageView.vue'),
          meta: { title: '用户管理', icon: 'User', requiresAdmin: true },
        },
        // AI 配置中心
        {
          path: 'ai-config',
          name: 'AiConfig',
          component: () => import('@/views/admin/AiConfigView.vue'),
          meta: { title: 'AI配置中心', icon: 'SetUp', requiresAdmin: true },
        },
        // 告警中心
        {
          path: 'alerts',
          name: 'Alerts',
          component: () => import('@/views/admin/AlertsView.vue'),
          meta: { title: '告警中心', icon: 'Warning', requiresAdmin: true },
        },
        // RAG 评测
        {
          path: 'rag-eval',
          name: 'RagEval',
          component: () => import('@/views/admin/RagEvalView.vue'),
          meta: { title: 'RAG 评测', icon: 'TrendCharts', requiresAdmin: true },
        },
        // A/B 实验
        {
          path: 'ab-experiments',
          name: 'AbExperiments',
          component: () => import('@/views/admin/ExperimentView.vue'),
          meta: { title: 'A/B 实验', icon: 'Aim', requiresAdmin: true },
        },
        // 插件商店
        {
          path: 'plugin-store',
          name: 'PluginStore',
          component: () => import('@/views/PluginStoreView.vue'),
          meta: { title: '插件商店', icon: 'Box', requiresAdmin: true },
        },
        // 审计中心
        {
          path: 'audit',
          name: 'Audit',
          component: () => import('@/views/admin/AuditView.vue'),
          meta: { title: '审计中心', icon: 'DocumentChecked', requiresAdmin: true },
        },
        // Trace 追踪
        {
          path: 'trace',
          name: 'Trace',
          component: () => import('@/views/admin/TraceView.vue'),
          meta: { title: 'Trace 追踪', icon: 'Share', requiresAdmin: true },
        },
        // TechBlogHub
        {
          path: 'tech-blog/hub',
          name: 'TechBlogHub',
          component: () => import('@/views/tech-blog/TechBlogHubView.vue'),
          meta: { title: 'Tech Blog Hub', icon: 'Reading', requiresAdmin: true },
        },
        {
          path: 'tech-blog/articles',
          name: 'TechBlogArticles',
          component: () => import('@/views/tech-blog/TechBlogArticlesView.vue'),
          meta: { title: '博客文章', icon: 'Document', requiresAdmin: true },
        },
        {
          path: 'tech-blog/export',
          name: 'TechBlogExport',
          component: () => import('@/views/tech-blog/TechBlogExportView.vue'),
          meta: { title: '站点导出', icon: 'Download', requiresAdmin: true },
        },
        {
          path: 'tech-blog/stats',
          name: 'TechBlogStats',
          component: () => import('@/views/tech-blog/TechBlogStatsView.vue'),
          meta: { title: '标签统计', icon: 'PieChart', requiresAdmin: true },
        },
        // Agent Studio
        {
          path: 'agent-studio',
          name: 'AgentStudio',
          component: () => import('@/views/studio/AgentStudioView.vue'),
          meta: { title: 'Agent Studio', icon: 'User' },
        },
        // 创作输出中心
        {
          path: 'output-center',
          name: 'OutputCenter',
          component: () => import('@/views/studio/OutputCenterView.vue'),
          meta: { title: '输出中心', icon: 'DocumentChecked' },
        },
        // Skills 市场
        {
          path: 'skills',
          name: 'Skills',
          component: () => import('@/views/studio/SkillsView.vue'),
          meta: { title: 'Skills 市场', icon: 'Suitcase' },
        },
        // 笔记
        {
          path: 'notes/:id?',
          name: 'Notes',
          component: () => import('@/views/studio/NotesView.vue'),
          meta: { title: '笔记', icon: 'Notebook', stableKey: true },
        },
        // Wiki
        {
          path: 'wiki/:id?',
          name: 'Wiki',
          component: () => import('@/views/studio/WikiView.vue'),
          meta: { title: 'Wiki', icon: 'Collection', stableKey: true },
        },
        // 成长画像
        {
          path: 'growth',
          name: 'Growth',
          component: () => import('@/views/studio/GrowthView.vue'),
          meta: { title: '成长画像', icon: 'Medal' },
        },
        // 个人中心
        {
          path: 'profile',
          name: 'Profile',
          component: () => import('@/views/user/ProfileView.vue'),
          meta: { title: '个人中心', icon: 'Setting' },
        },
      ],
    },
    // 离线页面
    {
      path: '/offline',
      name: 'Offline',
      component: () => import('@/views/OfflineView.vue'),
      meta: { requiresAuth: false },
    },
    // 404
    {
      path: '/:pathMatch(.*)*',
      redirect: '/',
    },
  ],
})

// 全局路由守卫
router.beforeEach(async (to, _from, next) => {
  const userStore = useUserStore()

  if (to.meta.requiresAuth === false) {
    // 已登录访问登录页，跳转首页
    if (userStore.isLoggedIn && (to.path === '/login' || to.path === '/register')) {
      return next('/')
    }
    return next()
  }

  // 未登录跳转登录页
  if (!userStore.isLoggedIn) {
    return next(`/login?redirect=${to.path}`)
  }

  // 加载用户信息
  if (!userStore.userInfo) {
    try {
      await userStore.fetchUserInfo()
    } catch {
      userStore.clearSession()
      return next('/login')
    }
  }

  // 管理员页面权限校验
  if (to.meta.requiresAdmin && !userStore.isAdmin) {
    return next('/chat')
  }

  next()
})

export default router
