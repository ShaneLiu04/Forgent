export interface NavItem {
  path: string
  label: string
  icon: string
  /** 命令面板里的补充检索词 */
  keywords?: string
  requiresAdmin?: boolean
}

export interface NavGroup {
  label: string
  items: NavItem[]
}

export const navGroups: NavGroup[] = [
  {
    label: '工作台',
    items: [
      { path: '/chat', label: '智能问答', icon: 'ChatDotRound', keywords: 'chat rag 问答 对话' },
      { path: '/command', label: '任务指挥', icon: 'Operation', keywords: 'craft command agent 任务 编排' },
      {
        path: '/agent-studio',
        label: 'Agent Studio',
        icon: 'MagicStick',
        keywords: 'agent studio 智能体 自定义 测试对话',
      },
      { path: '/skills', label: 'Skills 市场', icon: 'Suitcase', keywords: 'skill skills 技能 模板 prompt 市场' },
    ],
  },
  {
    label: '知识',
    items: [
      { path: '/notes', label: '笔记', icon: 'Notebook', keywords: 'note notes 笔记 双链 backlink' },
      { path: '/wiki', label: 'Wiki', icon: 'Collection', keywords: 'wiki 知识空间 页面树 文档' },
      { path: '/output-center', label: '输出中心', icon: 'Files', keywords: 'output 产出 报告 测验' },
      { path: '/knowledge', label: '知识库', icon: 'FolderOpened', keywords: 'knowledge kb 文档', requiresAdmin: true },
      { path: '/tech-blog/hub', label: 'Tech Blog', icon: 'Reading', keywords: 'blog 博客 抓取', requiresAdmin: true },
      { path: '/mcp', label: 'MCP 工具', icon: 'Connection', keywords: 'mcp tool 工具', requiresAdmin: true },
    ],
  },
  {
    label: '洞察',
    items: [
      { path: '/growth', label: '成长画像', icon: 'Medal', keywords: 'growth profile 画像 成长 学习 热力图' },
      { path: '/dashboard', label: '数据大屏', icon: 'DataAnalysis', keywords: 'dashboard 统计', requiresAdmin: true },
      { path: '/rag-eval', label: 'RAG 评测', icon: 'TrendCharts', keywords: 'eval 评测 recall', requiresAdmin: true },
      { path: '/ab-experiments', label: 'A/B 实验', icon: 'Aim', keywords: 'ab experiment 实验', requiresAdmin: true },
      { path: '/trace', label: 'Trace 追踪', icon: 'Share', keywords: 'trace 链路', requiresAdmin: true },
      { path: '/audit', label: '审计中心', icon: 'DocumentChecked', keywords: 'audit 审计', requiresAdmin: true },
    ],
  },
  {
    label: '管理',
    items: [
      { path: '/users', label: '用户管理', icon: 'UserFilled', keywords: 'users 用户', requiresAdmin: true },
      { path: '/ai-config', label: 'AI 配置', icon: 'SetUp', keywords: 'config 模型 配置', requiresAdmin: true },
      { path: '/alerts', label: '告警中心', icon: 'Bell', keywords: 'alert 告警', requiresAdmin: true },
      { path: '/plugin-store', label: '插件', icon: 'Box', keywords: 'plugin 插件', requiresAdmin: true },
    ],
  },
]

export const allNavItems = navGroups.flatMap((g) => g.items.map((item) => ({ ...item, group: g.label })))

export function findNav(path: string) {
  return [...allNavItems].sort((a, b) => b.path.length - a.path.length).find((item) => path.startsWith(item.path))
}
