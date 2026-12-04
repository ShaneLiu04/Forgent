# AgentCraft-Claw 代码与报告深度对照及优化报告

> **分析日期**：2026-07-05  
> **代码基线**：`C:\Users\ftlxy\Documents\【coding】\AgentCraft-Claw` 当前 HEAD  
> **对照对象**：
> - R1 `report/AgentCraft-Claw_Technical_Architecture_Report.md`（v1.2，4383 行）
> - R2 `report/agentcraft-architecture-assessment.md`（评估与演进建议，417 行）
> - R3 `report/Prompt_OpenClaw_Loop_Harness_Integration.md`（Loop/Harness 整合设计 Prompt）
>
> **说明**：本报告不是简单复述报告内容，而是把报告中的每一句话/每一个架构主张“翻译”回具体代码文件、类、方法，并标注实现程度、偏差与可优化点，便于按图索骥地学习、定位与改造。

---

## 1. 总体结论：报告是代码的“理想化翻译”，代码是报告的“工程化落地”

| 维度 | 结论 | 量化感受 |
|------|------|----------|
| **主线能力对应度** | R1/R2 描述的核心能力（七步 RAG、双路径 CraftEngine、Swarm、Loop/Harness、四级记忆、TechBlogHub、可观测性、安全护栏）均能在源码中找到明确落点 | 约 **80%–85%** |
| **高阶能力对应度** | GraphRAG、RL/PPO、多租户/计费/合规、独立 MCP Server 传输层、OpenClaw 事件回推、Budget 真实消耗等，多数处于“骨架/开关化/默认关闭”状态 | 约 **40%–50%** |
| **工程细节一致性** | 环境变量命名、Docker Compose 缩进、schema.sql 与 agentcraft.sql 同步、前端图标按需加载、TypeScript 类型检查等存在多处不一致 | 约 **60%** |
| **R3 对应度** | R3 是一份“未来整合方案 Prompt”，其中 LoopHarnessMediator、统一 AuditEvent、QuotaEnforcer、独立 MCP Server 等尚未实现；现有 Loop/Harness 是其基础骨架 | 约 **30%–40%** 已具备基础 |

**一句话判断**：当前仓库已经从一个“蓝图 + 大量 stub”演进为 **可构建、可运行、可测试、可观测** 的 Agentic 知识系统；报告对已实现的部分描述基本准确，对未完全闭环的部分也做了诚实披露，但工程配置层（env/docker-compose/schema）的“隐性不一致”比报告中披露的更多，需要在进入生产前优先治理。

---

## 2. 后端源码 ↔ R1/R2 逐模块深度对照

> 后端源码规模：`backend/src/main/java/com/simon/agentcraft/` 约 **508 个 Java 文件 / 107,664 行**；测试目录 **58 个测试类 / 12,622 行**。

### 2.1 RAG 七步检索链（R1 §5.2 / R2 §1.2）

| 报告组件 | 代码位置 | 实现状态 | 备注 |
|----------|----------|----------|------|
| `RagPipeline` 七步链入口 | `backend/src/main/java/com/simon/agentcraft/service/rag/RagPipeline.java` | ✅ 已落地 | 实际调用链完整 |
| `QueryRewriter` | `service/rag/QueryRewriter.java` | ✅ | 改写失败降级为原始查询 |
| `VectorRetriever` | `service/rag/VectorRetriever.java` | ✅ | 调用 Milvus / Python gRPC Embedding fallback |
| `BM25Retriever` | `service/rag/BM25Retriever.java` | ✅ | Lucene 本地索引 |
| `RRFFusion` | `service/rag/RRFFusion.java` | ✅ | K=60 倒数排序融合 |
| `CrossEncoderReranker` | `service/rag/CrossEncoderReranker.java` | ✅ | DashScope 远程 + `LocalReranker` 本地 fallback |
| `ContextCompressor` | `com/simon/agentcraft/retrieval/ContextCompressor.java` | ✅ | **包路径与报告 `service.rag` 不一致**，报告 R1 §4.6.5 已注明 |
| `PromptAssembler` | `service/rag/PromptAssembler.java` | ✅ | |
| `ProvenanceService` 答案溯源 | `service/rag/ProvenanceService.java` | ✅ | 句子级溯源写入 `qa_message.provenance` |
| `QueryIntentCacheService` | `service/rag/QueryIntentCacheService.java` | ✅ | Embedding 余弦相似 >0.95 命中缓存 |
| `QueryComplexityAnalyzer` 链路剪枝 | `service/rag/QueryComplexityAnalyzer.java` | ✅ | 简单查询跳过 Rewriter / 联网搜索 / BM25 / 压缩 |
| `GraphRagService` | `graphrag/GraphRagService.java` / `GraphBuilderService.java` | ⚠️ 骨架，默认关闭 | `graphrag.enabled=false`；实体关系提取以正则+规则为主 |
| 检索置信度联动降级 | `safety/GuardRailService.java` | ❌ 未联动 | R1 §4.6.5、R2 §1.2 均指出未结合置信度做输出降级 |

**学习建议**：从 `RagPipeline.execute(...)` 开始单步调试，依次跟入 7 个组件；重点关注 `QueryComplexityAnalyzer` 的剪枝条件与 `CrossEncoderReranker` 的 fallback 策略。

### 2.2 Craft Engine / OTAC / Swarm（R1 §5.1、§5.6 / R2 §1.2）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| ReAct/RAG 路径 `agent/CraftEngine` | `agent/CraftEngine.java` | ✅ | 走 `conversation/message` 表；SelfReflection 固定最多 2 轮 |
| OTAC/Swarm 路径 `craft/CraftEngine` | `craft/CraftEngine.java` | ✅ | 走 `qa_conversation/qa_message` 表 |
| 双路径并存 | 同时存在 `agent/` 与 `craft/` | ✅（已知问题） | R1/R2 均明确披露 |
| `AutoPlanner` | `craft/AutoPlanner.java` | ⚠️ | 关键词匹配 + 硬编码模板，未启用 `SelfEvolvingPlanner` |
| `SelfEvolvingPlanner` | `craft/SelfEvolvingPlanner.java` | ⚠️ 未启用 | 维护工具概率矩阵但未被主流程使用 |
| `SwarmOrchestrator` | `swarm/SwarmOrchestrator.java` | ✅ | Kahn 拓扑分层并行 |
| `DagScheduler` | `swarm/DagScheduler.java` | ✅ | |
| 六个 Agent 角色 | `swarm/agent/` 下 Planner/Researcher/Analyst/Writer/Coder/Reviewer | ⚠️ | 按步骤类型一次性映射，非持续多轮 Agent |
| `CheckpointService` | `reflection/CheckpointService.java` | ✅ | PASS/FAIL/HUMAN 三态 |
| 有界线程池 | `craft/CraftEngine.java` | ✅ | core=2, max=min(CPU×2,16), queue=256, CallerRunsPolicy |
| 状态机 INIT/PLANNING/EXECUTING/CHECKPOINT/REVIEWING/COMPLETED/FAILED/TIMEOUT | `craft/CraftEngine.java` + `entity/CraftStatus.java` | ✅ | 超时 300 秒 |

**关键学习点**：两份 `CraftEngine` 的并存是理解当前系统演进史的最佳入口。想理解“旧 RAG 问答”看 `agent/CraftEngine`；想理解“OTAC + Swarm”看 `craft/CraftEngine`。

### 2.3 LoopEngine / HarnessEngine（R1 §5.1.5、§5.6 / R3 全文）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| 四级 Loop：Otac / Reviewer / Reflection / Budget | `loop/engine/LoopEngine.java` + `OtacLoop` / `ReviewerLoop` / `ReflectionLoop` / `BudgetLoop` | ✅ | 优先级 @Order 10/20/30/50 |
| `HarnessEngine` 四级约束 | `harness/HarnessEngine.java` + `InputHarness` / `OutputHarness` / `StepHarness` / `CheckpointHarness` | ✅ | PRE_INPUT / PRE_EXECUTION / PER_STEP / POST_OUTPUT |
| `UrlWhitelistHarness` | `harness/UrlWhitelistHarness.java` | ✅ | BrowserClaw URL 白名单 |
| POST_OUTPUT 完全覆盖 | `craft/CraftEngine.java` | ⚠️ | R1 §4.6.3 指出复杂模式最终输出未完全经过 OutputHarness |
| Budget 真实 token/time 累计 | `loop/BudgetLoop.java` / `BudgetTracker.java` | ⚠️ | 代码存在，但复杂模式下未在运行时累计真实消耗 |
| `LoopHarnessMediator`（R3 提出） | 未找到同名类 | ❌ | R3 目标设计，当前未实现 |
| 统一 `AuditEvent` 流水线（R3 提出） | `service/AuditService.java` + `controller/AuditController.java` | ⚠️ | 有审计查询接口，但 Loop/Harness/OpenClaw 事件未统一入审计流 |

**学习建议**：把 `loop/engine/LoopEngine.evaluate(...)` 作为 Loop 总控入口；把 `harness/HarnessEngine.evaluate(...)` 作为约束插入点入口；对比 R3 中提出的 `LoopHarnessMediator`，可清晰看到当前缺失的“决策冲突协调层”。

### 2.4 四级记忆层（R1 §4.2.5、§5.x / R2 §1.2）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| `SharedMemoryBus` Working Memory | `memory/SharedMemoryBus.java` | ✅ | Redis Hash，TTL 2 小时，craft-scoped |
| `SemanticMemoryService` | `memory/SemanticMemoryService.java` | ✅ | MySQL `semantic_memory` |
| `EpisodicMemoryService` | `memory/EpisodicMemoryService.java` | ✅ | MySQL `episodic_memory` |
| `ProceduralMemoryLoader` | `memory/ProceduralMemoryLoader.java` | ✅ | 启动加载到 Redis 全局命名空间 |
| `MemoryRecallService` 四路召回 + RRF | `memory/MemoryRecallService.java` | ✅ | 但召回打分基于关键词 token 重叠 |
| 向量语义召回 | `semantic_memory.content_vector_id` 字段 | ❌ | 字段存在，未写入/读取 Milvus |
| Procedural Memory 运行时回写 MySQL | `memory/SharedMemoryBus.java` | ⚠️ | 运行时策略写入 Redis，不实时回写 MySQL |

**学习建议**：记忆层是“外循环/元循环”的基础。建议先看 `MemoryRecallService.recall(...)` 的打分逻辑，再对照 R3 提出的“Episodic 驱动 QueryRewriter、Procedural 驱动 AutoPlanner”目标，理解当前差距。

### 2.5 AI 配置中心 / A/B 实验（R1 §5.3 / R2 §1.2）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| `AiConfigHolder` 热更新 | `config/AiConfigHolder.java` | ✅ | `AtomicReference<ChatModel>` 原子替换 |
| `AiConfigInitializer` 默认初始化键 | `config/AiConfigInitializer.java` | ⚠️ | 代码实际初始化 **18 个键**（R1/R2 口径为 16） |
| 28+ 可扩展键 | `docs/agentcraft.sql` | ✅ | 数据库可扩展 |
| 未消费键 | 多处 | ⚠️ | `llm.max_tokens`、`cache.enable`、`safety.max_retries` 等未在代码中消费 |
| Nacos 热更新 | `config/NacosConfig.java` / `NacosConfigListener.java` | ✅ | 监听 `agentcraft-config` 变化刷新配置 |
| A/B 实验三表 + 稳定哈希 | `abtest/ExperimentRouter.java` | ✅ | 稳定哈希分流 |
| variant 独立 ChatModel 缓存 | `config/AiConfigHolder.java` | ✅ | 按 variant 缓存独立模型 |

**注意**：R1 第 144 行写“默认初始化 16 个核心键”，R2 第 16 行也写“16 个键”。实际 `AiConfigInitializer.defaultConfigs()` 列出 18 个 `build(...)` 调用（含 `llm.base_url`、`llm.api_key`、`llm.embedding_model`、`web_search.enabled`、`web_search.tavily_api_key`、`web_search.tavily_endpoint`）。这是“报告口径”与“代码现状”的轻微不一致，不影响运行。

### 2.6 MCP / OpenClaw / WebBridge（R1 §5.7 / R2 §1.2 / R3 §5、§7）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| 内部 MCP 工具注册 | `config/McpToolsConfig.java` | ✅ | `@Tool` 注解暴露给 Spring AI |
| `OpenClawController` 任务提交 | `openclaw/OpenClawController.java` | ✅ | `POST /api/openclaw/tasks` |
| `OpenClawGateway` 鉴权/分发 | `openclaw/OpenClawGateway.java` | ✅ | 含 `emitEvent(...)` 方法 |
| `OpenClawGateway.emitEvent()` 被调用 | 全局搜索 | ❌ | `emitEvent` 仅定义，无调用点 |
| 独立 MCP Server 传输层 `/mcp/sse`、`/mcp/message` | 未找到 | ❌ | R1 §4.6.6 已披露缺失 |
| Quota / Audit 拦截 | 未找到 | ❌ | R1/R3 均指出缺失 |
| `BrowserClaw` / `WebBridgeService` | `webbridge/WebBridgeService.java` / `claw/BrowserClaw.java` | ✅ | Playwright 真实 Chromium |
| `UrlWhitelistHarness` | `harness/UrlWhitelistHarness.java` | ✅ | 拦截非法 URL |
| `ClawRegistry` | `claw/ClawRegistry.java` | ✅ | 内部工具注册中心 |
| `AgentRegistryService` / `AgentTaskDelegator` | `openclaw/interop/` | ✅ | 外部 Agent 注册与委派 |

**学习建议**：OpenClaw 是理解“内部工具如何对外开放”的关键。建议读 `OpenClawGateway.java` 的 `submitTask` 与 `emitEvent` 两个方法，再全局搜索 `emitEvent` 调用，即可直观看到“协议网关已建好，但事件回推未接入主链路”的现状。

### 2.7 安全、审计、脱敏（R1 §9 / R2 §1.2）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| `GuardRailService` 七维检查 | `safety/GuardRailService.java` | ✅ | 规则 + Embedding + gRPC 安全检测 |
| `DataMaskingEngine` | `masking/DataMaskingEngine.java` | ✅ | FULL/PARTIAL/HASH/REPLACE/AES 五级策略 |
| JWT 24h + Refresh 7d | `security/JwtAuthenticationFilter.java` / `JwtTokenProvider.java` | ✅ | |
| BCrypt 密码 | `security/PasswordEncoderConfig.java` | ✅ | |
| CORS 白名单 | `config/SecurityConfig.java` / `CorsConfig.java` | ✅ | 通过 `CORS_ALLOWED_ORIGINS` |
| SSE 一次性 ticket | `security/SseTicketFilter.java` | ✅ | |
| `ApiKeyAuthFilter` | `openapi/ApiKeyAuthFilter.java` | ✅ | |
| 审计服务 | `service/impl/AuditServiceImpl.java` / `controller/AuditController.java` | ✅ | 查询/导出 |
| API 限流 | 未显式找到 | ⚠️ | R1 §9.7 指出“无显式配置” |

### 2.8 可观测性与告警（R1 §5.9 / R2 §1.2）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| `MetricsService` 指标封装 | `metrics/MetricsService.java` | ✅ | |
| 8 条 Prometheus 告警规则 | `infra/prometheus/alerts.yml` | ✅ | |
| Alertmanager 多渠道 | `infra/alertmanager/alertmanager.yml` | ✅ | 后端 webhook + 短信/钉钉/飞书 |
| `AlertNotificationService` | `service/impl/AlertNotificationServiceImpl.java` | ✅ | 归一化存储最近 200 条告警 |
| Prometheus scrape 范围 | `infra/prometheus/prometheus.yml` | ❌ | 仅 backend job，未覆盖 python-ai-service、model-training-service、worker、vLLM、frontend |
| Loki 自定义 retention/label | `docker-compose.yml` 中 loki 服务 | ❌ | 使用镜像默认配置 |
| Grafana 大盘 | `infra/grafana/dashboards/agentcraft-claw.json` | ✅ | 面板较少 |

### 2.9 TechBlogHub（R1 §5.8 / R2 §1.2）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| 四层 DAG 抓取 | `techblog/crawl/TechBlogCrawlService.java` | ✅ | Discover → Fetch → 加工 → Review → Index → Export |
| RSS/Sitemap/API/Tavily 发现 | `techblog/tool/BlogDiscoveryTool.java` | ✅ | |
| 翻译/摘要/标签 | `techblog/tool/TranslationTool.java` / `SummarizeTool.java` / `TaggingTool.java` | ✅ | |
| Reviewer 四维度评分 | `techblog/review/TechBlogReviewer.java` | ✅ | |
| 向量索引 `tech_blog_articles` | `techblog/index/TechBlogIndexService.java` | ✅ | |
| 离线站点导出 ZIP + MinIO | `techblog/tool/StaticSiteGeneratorTool.java` | ✅ | |
| TechBlogHub 告警规则 | `infra/prometheus/alerts.yml` | ✅ | 抓取失败 / 导出慢 |

### 2.10 知识库版本与增量更新（R1 §6.1 / R2 §1.2）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| `KbDocumentVersion` | `entity/KbDocumentVersion.java` | ✅ | |
| 内容哈希 diff | `service/impl/DocumentProcessTask.java` | ✅ | keep/add/remove |
| 细粒度向量删除 | `service/knowledge/MilvusService.java` | ✅ | `deleteByVectorIds` |
| 异步 Worker 处理 | `service/impl/DocumentProcessTask.java` | ✅ | 独立线程池 + 并发去重 |

### 2.11 性能与成本优化（R2 §A / R1 §10）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| 多级缓存 L1 Caffeine / L2 Redis / L3 DB | `service/impl/MultiLevelCacheService.java` | ✅ | |
| Query Intent Cache | `service/rag/QueryIntentCacheService.java` | ✅ | |
| RAG 链路剪枝 | `service/rag/QueryComplexityAnalyzer.java` | ✅ | |
| 连接池优化 | `config/HttpConnectionPoolConfig.java` / `MilvusClientPool.java` | ✅ | |
| `ResilientChatModel` | `llm/resilience/ResilientChatModel.java` | ✅ | 熔断/限流/隔离/超时 |
| 分层模型策略 | `model/TaskComplexityAnalyzer.java` / `ModelSelector.java` / `ModelRegistry.java` | ✅ | |
| LLM 成本追踪 | `service/impl/LlmCostTrackingService.java` | ⚠️ | 表与记录逻辑存在，但预算运行时累计/告警阈值读取未闭环 |

### 2.12 Phase 4 平台化与其它高阶能力（R1 §4.6.8 / R2 §1.2、§5）

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| 多租户 `tenant/` | `tenant/` 包 | ⚠️ | 表/Controller/Entity 存在，缺少完整主 Service |
| 计费 `billing/` | `billing/` 包 | ⚠️ | 同上 |
| API Key `openapi/` | `openapi/` 包 | ⚠️ | API Key 管理有，未在核心链路透传 |
| 协作 `collab/` | `collab/` 包 | ⚠️ | 默认关闭 |
| TTS `tts/` | `tts/` 包 | ⚠️ | 默认关闭 |
| 水印 `watermark/` | `watermark/` 包 | ⚠️ | 默认关闭 |
| 合规 `compliance/` | `compliance/` 包 | ⚠️ | 检查项多为配置模拟 |
| GraphRAG Neo4j | `graphrag/` 包 | ⚠️ | 默认关闭 |
| RL/PPO | `rl/` 包 | ⚠️ | `agentcraft.rl.enabled=false`，`_ppo_update` 占位 |
| 模型训练框架 | `model-training-service/` | ⚠️ | LLaMA-Factory 未默认安装 |
| Agent 动态协商 | `swarm/negotiation/` | ✅ | `NegotiationEngine` + ContractNet/Voting |

---

## 3. 前端源码 ↔ R1/R2 逐模块深度对照

> 前端源码规模：`frontend/src/` 约 14 个 API 模块、17+ 视图、Liquid Glass 组件、PWA。

| 报告描述 | 代码位置 | 实现状态 | 偏差说明 |
|----------|----------|----------|----------|
| 智能问答 SSE 流式 | `views/chat/ChatView.vue` | ✅ | 处理 token/intent/rewrite/retrieval/rerank/reflection/done |
| Craft 任务指挥中心 | `views/command/CommandCenter.vue` | ✅ | plan/token/checkpoint/agent_status/done |
| 数据大屏 ECharts | `views/dashboard/DashboardView.vue` | ✅ | 真实表数据 |
| 知识库 + 版本管理 | `views/knowledge/KnowledgeView.vue` / `KbVersionView.vue` | ✅ | 版本 diff |
| TechBlogHub 管理后台 | `views/tech-blog/Hub.vue` / `Articles.vue` / `Export.vue` / `Stats.vue` | ✅ | tag 过滤/排序 |
| AI 配置中心 / 告警 / 审计 / A/B 实验 / RAG 评测 / Trace | `views/admin/*.vue` | ✅ | |
| MCP 控制台 | `views/mcp/McpView.vue` | ✅ | 但成功率列硬编码 `--` |
| Liquid Glass 主题 | `styles/liquid-glass.css` / `components/liquid/*.vue` | ✅ | |
| PWA + Service Worker | `registerServiceWorker.ts` / `utils/offline.ts` / `vite.config.ts` | ✅ | |
| 插件商店 | `views/PluginStoreView.vue` | ⚠️ | 使用原生 `fetch` 而非统一 request.ts；token key 不一致 |
| Element Plus 图标按需 | `main.ts` | ❌ | 全局循环注册全部图标，与 R2 优化建议矛盾 |
| TypeScript 类型检查 | 全项目 | ❌ | `npm run type-check` 失败（yjs 缺失、type import 语法、图标引用错误等） |
| 前端 README | `frontend/README.md` | ❌ | 不存在 |
| TechBlog 导出状态轮询 | `views/tech-blog/TechBlogExportView.vue` | ⚠️ | 使用 `setTimeout(3000)` 模拟完成，未真实轮询 |

---

## 4. 部署 / 基建 / 数据库 ↔ R1/R2 深度对照

### 4.1 docker-compose.yml

- **服务数量**：实际 **18 个服务**（含 MySQL、Redis、etcd、MinIO、Milvus、Backend、Frontend、Loki、Prometheus、Grafana、Alertmanager、RabbitMQ、Nacos、Jaeger、Neo4j、python-ai-service、worker、vllm-planner、vllm-reviewer、model-training-service、opa）。R1 第八章示例较简化，R2 已更新为 18 服务。
- **healthcheck / restart**：`restart: unless-stopped` 全部配置；但 RabbitMQ/Nacos/Jaeger/Neo4j/python-ai-service/worker/model-training-service/vLLM **无 healthcheck**。
- **严重缩进错误**：`backend` 服务 `environment:` 块中，从 `JAEGER_ENDPOINT`（line 229）到 `OPA_URL`（line 263）仅缩进 4 空格，与 `environment:` 同级，导致约 **35 个环境变量未正确注入容器**。这是 R1 §8.7 与 R2 §1.3.1 均披露并被我们直接验证的问题。

### 4.2 环境变量一致性（关键问题）

| 变量 | `.env.example` | `docker-compose.yml` | `application.yml` | 状态 |
|------|----------------|----------------------|-------------------|------|
| `BAILIAN_API_KEY` | ✅ | ✅ | ✅ | 一致 |
| `JWT_SECRET` | ✅ | ✅ | ✅ | 一致 |
| `OPENCLAW_API_KEY` | ✅ | ✅ | ✅ `${OPENCLAW_API_KEY:}` | 已修复（2026-07-06） |
| `AGENTCRAFT_RL_ENABLED` | ✅ | ✅ | ✅ `${AGENTCRAFT_RL_ENABLED:false}` | 已统一（2026-07-06） |
| `SSO_ENABLED` | ✅ | ✅ | ✅ | 已修复（2026-07-06） |
| `LOCAL_MODEL_BASE_URL` | ✅ | ✅ | ✅ | 已修复（2026-07-06） |
| `TEI_BASE_URL` | ✅ | ✅ | ✅ | 已修复（2026-07-06） |
| `MULTIMODAL_OCR_ENGINE` | ✅ | ✅ | ✅ | 已修复（2026-07-06） |
| `AGENT_INTEROP_CALLBACK_SECRET` | ✅ | ✅ | ✅ | 已修复（2026-07-06） |
| `MASKING_ENABLED` / `MASKING_DEFAULT_LEVEL` | ✅ | ✅ | ✅ `${MASKING_ENABLED:true}` / `${MASKING_DEFAULT_LEVEL:L2_API}` | 已修复（2026-07-06） |

### 4.3 数据库脚本一致性

| 问题 | `docs/agentcraft.sql` | `backend/src/test/resources/schema.sql` | 影响 |
|------|------------------------|------------------------------------------|------|
| `api_key` 表重复定义 | ✅ 已合并为单一权威定义 | ✅ 与生产 schema 对齐 | 已修复（2026-07-06） |
| `craft_agent_message` 表 | ✅ 存在 | ✅ 已补充 | 已修复（2026-07-06） |
| Phase 4 表（collab/tts/watermark 等） | ✅ | ✅ | 一致 |

### 4.4 Prometheus / Loki

- `prometheus.yml` 仅配置 `agentcraft-backend` 一个 scrape job，未覆盖 python-ai-service、model-training-service、worker、vLLM、frontend。
- `loki` 服务使用镜像默认 `local-config.yaml`，无自定义 retention/label 策略。

---

## 5. Python AI 子服务 & 模型训练服务 ↔ R1/R2 对照

### 5.1 python-ai-service/

| 能力 | 代码 | 状态 |
|------|------|------|
| FastAPI + gRPC 双入口 | `app/main.py` / `app/grpc_server.py` | ✅ |
| Embedding | `app/services/embedding_service.py`（sentence-transformers） | ✅ |
| Rerank | `app/services/rerank_service.py`（CrossEncoder） | ✅ |
| OCR | `app/services/ocr_service.py`（EasyOCR） | ✅ |
| Safety | `app/services/safety_service.py`（transformers 文本分类 + 关键词降级） | ⚠️ |
| Prometheus /metrics | 端点存在，但无自定义指标注册 | ⚠️ |

### 5.2 model-training-service/

| 能力 | 代码 | 状态 |
|------|------|------|
| FastAPI 训练接口 | `app/api/training_api.py` | ✅ |
| LLaMA-Factory CLI 封装 | `app/training/llama_factory.py` | ⚠️ 优先调用 CLI，降级 fallback 未实现 |
| LLaMA-Factory 依赖 | `requirements.txt` | ❌ `# llama-factory>=0.8.0` 被注释，默认未安装 |
| PPO 训练 | `app/training/ppo_trainer.py` | ❌ `_ppo_update` 占位，仅返回模拟统计 |

---

## 6. R3（Loop/Harness 整合优化 Prompt）↔ 代码现状对照

R3 不是现状报告，而是一份“假设你作为架构师，应如何整合 Loop/Harness/OpenClaw”的设计任务书。下面把 R3 提出的关键设计与当前代码做对照。

| R3 设计要求 | 当前代码现状 | 对照结论 |
|-------------|--------------|----------|
| `LoopHarnessMediator` 协调 Loop 与 Harness 决策冲突 | 不存在 | ❌ 待新增 |
| 统一 `Harness` 接口 + `Constraint` SPI，把 GuardRail/Checkpoint/Quota/Audit 重构为 Constraint | 当前 GuardRail/Checkpoint 独立，无统一 Constraint SPI | ⚠️ 需大改 |
| 五级插入点：PreInput / PreExecution / PerStep / PostOutput / PreCallback | HarnessEngine 已实现四级，缺 PreCallback 或命名不同 | ⚠️ 需对齐 |
| 四级配额：请求/会话/租户/全局 | `llm_budget` 表存在，无读取服务 | ❌ 待实现 |
| 统一 `AuditEvent` 事件流 | `AuditService` 有查询，无统一事件流 | ⚠️ 待实现 |
| OpenClaw callback 事件：`loop_round` / `harness_decision` / `checkpoint` / `done` | `emitEvent` 未调用 | ❌ 待接入 |
| 独立 MCP Server 传输层 `/mcp/sse`、`/mcp/message` | 不存在 | ❌ 待实现 |
| 外循环经验回写 Episodic / Procedural | 存储已实现，回写逻辑较浅 | ⚠️ 待深化 |
| 元循环参数自适应 | 无 | ❌ 待实现 |
| 前端 Loop 监控 / Harness 策略配置 / OpenClaw 接入管理 | 不存在 | ❌ 待新增 |

**结论**：R3 描述的是 **v1.2+ 的目标架构**，当前代码完成了约 30%–40% 的基础（LoopEngine、HarnessEngine、SharedMemoryBus、OpenClawGateway 骨架），剩余 60% 需要按 R3 的九维度方案逐步落地。

---

## 7. 关键偏差与风险清单（按优先级排序）

| 优先级 | 问题 | 证据 | 影响 | 修复建议 |
|--------|------|------|------|----------|
| **P0** | `docker-compose.yml` backend `environment` 缩进错误 | line 229–263 仅 4 空格缩进 | 35+ 环境变量未注入，GraphRAG/RL/Nacos/RabbitMQ/告警等默认失效 | 统一缩进为 6 空格 |
| **P0** | `docs/agentcraft.sql` 中 `api_key` 表重复定义 | line 1024 与 1117 | 生产初始化失败 | 删除重复段 |
| **P1** | `RL_ENABLED` 与 `AGENTCRAFT_RL_ENABLED` 命名不一致 | `.env.example` / `docker-compose.yml` vs `application.yml` line 270 | `.env` 中关闭 RL 不生效 | ✅ 已统一前缀为 `AGENTCRAFT_RL_ENABLED`（2026-07-06） |
| **P1** | `OPENCLAW_API_KEY` 等变量仅在 README 出现 | `.env.example` 与 `application.yml` 缺失 | caller 无法按文档配置 | 补齐 `.env.example` 与 `docker-compose.yml` |
| **P1** | `backend/src/test/resources/schema.sql` 缺少 `craft_agent_message` | Grep 无匹配 | H2 集成测试可能失败 | 补充建表语句 |
| **P1** | `OpenClawGateway.emitEvent()` 未被调用 | Grep 仅一处定义 | 外部 caller 收不到中间事件 | 在 CraftEngine/LoopEngine/Swarm 中插入事件回推 |
| **P1** | `MASKING_ENABLED` 写死为 true | `application.yml` | 无法通过环境变量关闭脱敏 | 改为 `${MASKING_ENABLED:true}` |
| **P2** | Prometheus 仅 scrape backend | `infra/prometheus/prometheus.yml` | 监控盲区 | ✅ 已增加 python-ai-service、model-training-service、vllm-planner、vllm-reviewer job；worker/frontend 待启用（2026-07-06） |
| **P2** | Loki 无自定义 retention/label | `docker-compose.yml` | 日志膨胀、查询慢 | ✅ 已新增 `infra/loki/loki-config.yaml` 并挂载，配置 30 天 retention 与标签策略（2026-07-06） |
| **P2** | LLM 成本追踪预算未闭环 | `LlmCostTrackingService` 有记录，无预算读取 | 成本失控风险 | ✅ 已将 `LLM_BUDGET_ALERT_THRESHOLD` 接入 `LlmCostProperties`，默认阈值可配置；`LLM_COST_MODELS` 字符串解析待后续补齐（2026-07-06） |
| **P2** | 前端 `npm run type-check` 失败 | `yjs` 缺失、图标引用错误等 | 类型不可靠 | ✅ 已修复所有类型错误，`npm run type-check` / `npm run build-only` 通过（2026-07-06） |
| **P2** | Element Plus 图标全局注册 | `frontend/src/main.ts` | 包体积大 | ✅ 已改为 `frontend/src/icons.ts` 按需注册（2026-07-06） |
| **P3** | 四级记忆未向量语义召回 | `MemoryRecallService` 关键词 token 重叠 | 记忆召回精度低 | 接入 Embedding 向量召回 |
| **P3** | GraphRAG / RL / PPO 占位 | 默认关闭或 fallback 未实现 | 高级能力不可用 | 按 R2 路线图逐步补齐 |

---

## 8. 按报告章节反向索引（学习路线）

如果你是希望“按报告章节找到代码”的学习者，可以参考下表：

| 报告章节 | 学习目标 | 推荐入口代码 |
|----------|----------|--------------|
| R1 §4.2 六层架构 | 理解模块边界 | `backend/src/main/java/com/simon/agentcraft/` 各 package |
| R1 §5.1 Craft Engine | 理解 OTAC 状态机 | `craft/CraftEngine.java` |
| R1 §5.2 RAG 七步链 | 理解检索流程 | `service/rag/RagPipeline.java` |
| R1 §5.3 AI 配置中心 | 热更新机制 | `config/AiConfigHolder.java` |
| R1 §5.6 Loop/Harness | 约束与循环 | `loop/engine/LoopEngine.java` / `harness/HarnessEngine.java` |
| R1 §5.7 MCP/OpenClaw | 工具对外开放 | `config/McpToolsConfig.java` / `openclaw/OpenClawGateway.java` |
| R1 §5.8 TechBlogHub | 自动知识库 | `techblog/crawl/TechBlogCrawlService.java` |
| R1 §6 数据模型 | 表结构 | `docs/agentcraft.sql` |
| R1 §7 关键技术实现 | 性能与热更新 | `config/AiConfigHolder.java` / `service/rag/RagPipeline.java` |
| R1 §8 DevOps | 部署与监控 | `docker-compose.yml` / `infra/prometheus/*` |
| R1 §9 安全 | 认证与护栏 | `safety/GuardRailService.java` / `security/` |
| R2 §3 出彩功能 | 可解释溯源/健康度 | `service/rag/ProvenanceService.java` / `service/impl/StatsServiceImpl.java` |
| R3 全文 | Loop/Harness 整合目标 | 以现有 `loop/` / `harness/` / `openclaw/` 为基础，按 R3 设计新增 Mediator/Constraint/AuditEvent |

---

## 9. 优化与学习建议

### 9.1 如果你要“快速学习”

1. **先跑通最小闭环**：`mvn test` + `npm run build-only` + `docker compose config`（可立即发现缩进错误）。
2. **从 RAG 链路入手**：跟 `RagPipeline.execute(...)` 走一遍七步链，配合 R1 §5.2 的输入输出表。
3. **再看双 CraftEngine**：对比 `agent/CraftEngine.java` 与 `craft/CraftEngine.java`，理解“从旧 RAG 到新 OTAC/Swarm”的演进。
4. **最后看 Loop/Harness**：以 `loop/engine/LoopEngine.evaluate(...)` 和 `harness/HarnessEngine.evaluate(...)` 为入口，思考 R3 提出的 Mediator 层应放在哪。

### 9.2 如果你要“立即修复”

1. ✅ **P0**：已修复 `docker-compose.yml` backend environment 缩进（2026-07-06）。
2. ✅ **P0**：已删除 `docs/agentcraft.sql` 中重复的 `api_key` 定义（2026-07-06）。
3. ✅ **P1**：已统一 `RL_ENABLED` → `AGENTCRAFT_RL_ENABLED`，并补齐 `.env.example` 中缺失变量（2026-07-06）。
4. ✅ **P1**：已同步 `backend/src/test/resources/schema.sql`，补上 `craft_agent_message`（2026-07-06）。
5. **P1**：把 `OpenClawGateway.emitEvent(...)` 接入 `craft/CraftEngine` 与 `loop/LoopEngine` 的关键路径。

### 9.3 如果你要“按 R3 做架构升级”

1. 新增 `loop/harness/LoopHarnessMediator.java`，作为 Loop 重试/重规划与 Harness BLOCK/HUMAN 的仲裁者。
2. 抽象 `harness/constraint/Constraint` SPI，将 `GuardRailService`、`CheckpointService`、`BudgetTracker` 逐步迁移为 Constraint 实现。
3. 新增统一 `audit/AuditEvent` 模型，把 Metrics/Checkpoint/OpenClaw/Budget 事件统一入 `AuditService`。
4. 补齐独立 MCP Server 传输层（SSE/stdio），使外部 MCP Client 可直接发现系统工具。
5. 把四级记忆的 Semantic/Episodic/Procedural 召回从关键词 token 重叠升级为 Embedding 向量召回。

---

## 10. 结论

AgentCraft-Claw 的代码与三份报告之间呈现 **“骨架高度对应、细节存在偏差、高阶能力待闭合”** 的总体特征：

- **R1《技术架构报告》** 对已落地能力描述准确，对未闭环能力也做了坦诚披露；是一份额优秀的“代码理想化翻译”。
- **R2《系统架构评估与演进建议》** 比 R1 更贴近代码现状，披露的 docker-compose 缩进、环境变量命名、schema 不一致等问题均被验证。
- **R3《Loop/Harness 整合 Prompt》** 是下一阶段目标，当前代码提供了约 30%–40% 的基础，剩余需要按 R3 的框架新增 Mediator、Constraint SPI、统一审计流、独立 MCP Server 等。

**最重要的认知**：这份仓库已经不是一个“演示原型”，而是一个**正在演进的企业级 Agentic 系统**。学习时应把报告当“地图”，把代码当“地形”，重点观察“报告怎么说”与“代码怎么做”之间的 gap——这些 gap 正是理解架构决策、性能取舍与工程债务的最佳切口。
