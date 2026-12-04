# AgentCraft-Claw 代理协作指南

## 项目定位

AgentCraft-Claw 是一个基于 Spring Boot + Vue 3 的 Agentic 智能知识系统，核心能力包括：

- 七步 RAG 检索链（Vector + BM25 + RRF + Rerank + Compression）
- 目标驱动的 Craft Engine（SIMPLE / COMPLEX / COLLABORATIVE 三种模式）
- Swarm 多 Agent 协作编排（DAG 拓扑并行、Reviewer 深度校验、四级长期记忆召回 Working/Semantic/Episodic/Procedural）
- LoopEngine 执行循环（Otac / Reviewer / Budget / Reflection）与 HarnessEngine 约束治理（PRE_INPUT / POST_OUTPUT）
- OpenClaw 协议对外暴露工具能力，兼容 MCP 规范
- MCP 工具生态与 AI 配置中心热更新
- Tech Blog Hub：自动抓取 AI 大厂博客并生成离线知识库站点
- WebBridge 浏览器自动化：基于 Playwright 的真实 Chromium 驱动，支持 MCP / Agent 调用
- 知识库版本与增量更新：`KbDocumentVersion` + 内容哈希 diff，避免全量删除重建
- A/B 实验平台：稳定哈希分流、variant 级独立 ChatModel、实验指标统计
- Prometheus + Grafana + Loki + Alertmanager 可观测性栈

## 代码规范

- 后端：Java 17，Spring Boot 3.4，Spring AI 1.1.4，MyBatis-Plus 3.5.7
- 前端：Vue 3.5 + Vite 7 + TypeScript + Element Plus 2.13 + Pinia 3
- 桌面应用：Electron 35 + Vue 3 + TypeScript + electron-vite + electron-builder
- 所有新增后端代码必须包含单元测试或集成测试
- 环境变量与凭据禁止硬编码，统一通过 `.env` 注入；新增变量优先使用 `AGENTCRAFT_` 前缀，并在 `.env.example` / `docker-compose.yml` / `application.yml` / README 中同步落地
- 中文注释与日志，英文类名/方法名/变量名
- 线程池必须使用有界队列，禁止直接使用 `Executors.newCachedThreadPool()`
- 禁止空 catch 块；异常必须记录日志或转换为业务异常，确实可忽略时使用 `log.debug` 说明原因
- 前端 Element Plus 图标禁止 `import * as ElementPlusIconsVue` 全局注册，应维护 `frontend/src/icons.ts` 按需注册
- 前端全局异步错误必须通过拦截器或 `unhandledrejection` 统一处理，禁止静默吞掉 Promise 错误

## 构建与测试

```bash
# 后端
cd backend
mvn test
mvn clean package -DskipTests

# 前端
cd frontend
npm install
npm run type-check
npm run build-only
npm run lint      # ESLint 检查
npm run format    # Prettier 格式化

# 桌面应用
cd desktop
npm install
npm run type-check
npm run build
npm run compile   # 打包 Windows 安装程序
```

> 本地若无 Java/Maven，可直接使用 `docker compose up -d --build` 在容器内构建。

## 重要文件

| 文件 | 用途 |
|------|------|
| `docker-compose.yml` | 全栈一键部署 |
| `.env.example` | 环境变量模板 |
| `infra/alertmanager/alertmanager.yml` | 告警通知路由与接收器 |
| `infra/prometheus/alerts.yml` | Prometheus 告警规则 |
| `docs/agentcraft.sql` | 数据库初始化脚本 |
| `docs/operations-runbook.md` | 生产运维 Runbook |
| `backend/src/test/resources/application-test.yml` | 测试环境配置 |
| `backend/src/main/java/com/simon/agentcraft/techblog/` | TechBlogHub 模块（抓取/翻译/摘要/标签/索引/导出） |
| `desktop/` | Electron 桌面控制台（Docker 编排器 + 状态看板） |

## 修改注意事项

- 修改 `alertmanager.yml` 后需使用 `amtool check-config` 校验语法
- 修改 `.env.example` 时同步更新 `docker-compose.yml` 与 `README.md`
- 新增 Controller 端点需在 `SecurityConfig.WHITE_LIST` 中配置公开路径；OpenClaw 外部任务接口已移除白名单，需同时通过 Spring Security 认证与 `X-API-Key` 校验
- 新增告警通道需实现 `AlertChannel` 接口并注册为 Spring Bean
- 新增/修改 `craft_feedback` 表或 `CraftFeedback` 实体时，同步更新 `docs/agentcraft.sql` 与 `backend/src/test/resources/schema.sql`
- 修改 `SwarmOrchestrator` 时同步更新 `DagScheduler` 相关测试
- 修改 `LoopEngine` / `HarnessEngine` 时同步更新 README 中“执行循环与约束治理”章节及相关架构图
- 修改 `MemoryRecallService` / `SemanticMemoryService` / `EpisodicMemoryService` / `SharedMemoryBus` 时同步更新 README 中“记忆层”章节、相关架构图及 `MemoryRecallServiceTest` / `MemoryLayerIntegrationTest`
- Semantic / Episodic / Procedural Memory 表结构变更需同步更新 `docs/agentcraft.sql`、`backend/src/test/resources/schema.sql` 及对应 Entity / Mapper
- 新增或修改数据库表时，同步更新 `docs/agentcraft.sql` 与 `backend/src/test/resources/schema.sql`；战略创新表（`custom_agent`、`skill`、`generated_output`、`wiki`、`note` 等）变更需同步前端 API 类型与视图
- 新增 abtest 模块 Mapper 需在 `AgentCraftApplication` 的 `@MapperScan` 中追加包路径
- 修改 `AiConfigHolder`（AI 配置中心）时同步考虑 A/B 实验 variant 模型缓存一致性
- 修改知识库上传/解析/删除逻辑时同步更新 `docs/agentcraft.sql`、`backend/src/test/resources/schema.sql`、`KbDocumentVersion` 与 `MilvusService` 删除能力
- 新增 TechBlogHub MCP 工具需同步注册到 `McpToolsConfig` 并更新 MCP Server instructions
- 修改 TechBlogHub 抓取/Review/导出逻辑时同步更新 `infra/prometheus/alerts.yml` 与 Grafana 大盘
- 新增/修改 WebBridge 浏览器操作或 URL 白名单时同步更新 HarnessEngine 与 README 安全章节
- 文档修改优先保持 `README.md`、`report/agentcraft-architecture-assessment.md`、`report/AgentCraft-Claw_Technical_Architecture_Report.md` 一致
- 修改 `.env.example` 中桌面应用关心的字段（如 `BAILIAN_API_KEY`、`JWT_SECRET`、`MYSQL_ROOT_PASSWORD`）时，同步更新 `desktop/src/main/env-manager.ts` 的 `ENV_FIELDS`；渲染进程通过 `getEnvFields` IPC 动态获取，无需重复维护
- 修改 `.env.example`、管理员初始化方式（`AGENTCRAFT_ADMIN_*`，系统不含默认账号）、AI Config Center 字段、知识库上传与处理流程时，同步更新 `docs/getting-started.md`、`desktop/README.md` 与 `README.md#新用户配置指南`
- 桌面应用 IPC 接口变更时，同步更新 `desktop/src/main/types.ts`、`desktop/src/preload/index.ts` 与渲染进程调用方
- 桌面应用禁止开启 `nodeIntegration`，必须通过 `contextBridge` 在 preload 中按需暴露 API；禁止在渲染进程直接调用 `child_process`、`fs` 等 Node 模块
- 桌面应用路径与命令需兼容 Windows（PowerShell）与 Unix shell

## 测试策略

- 单元测试：不依赖 Spring 容器，使用 Mockito
- 集成测试：`@SpringBootTest` + H2 + MockMvc + `@MockitoBean`（Spring Boot 3.4 已弃用 `@MockBean`）
- H2 测试库表结构由 `backend/src/test/resources/schema.sql` 初始化，新增业务表必须同步更新
- Swarm 测试：stub ChatModel + mock SharedMemoryBus
- 运行集成测试：`mvn test -Dtest='*IntegrationTest'`
- Windows 本地若 JAVA_HOME 异常，可使用 Docker 构建镜像：`MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W)":/app -w /app agentcraft-backend:builder mvn test -Dspring.profiles.active=test`
