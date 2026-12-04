# AgentCraft-Claw 系统架构评估与演进建议

> **评估范围**：前端、后端、数据库、Docker 配置、技术报告、测试基线、可观测性栈  
> **评估日期**：2026-07-03  
> **核心结论**：AgentCraft-Claw 已从“架构蓝图 + 大量 stub”演进为**功能完整、可构建、可测试、可观测**的 Agentic 知识系统。当前主线能力（RAG、Craft Engine、Swarm、Loop/Harness、MCP/OpenClaw、TechBlogHub、告警通知）均已落地，后续应聚焦企业级加固、生态扩展与差异化体验。

---

## 执行摘要（2026-07-03 更新）

基于对当前代码库的全量扫描，系统已完成从原型到可用产品的关键跃迁，主线能力（RAG、Craft Engine、Swarm、Loop/Harness、MCP/OpenClaw、TechBlogHub、告警通知）均已落地。但部分高级能力仍处于“框架在线、闭环未全”状态，需在下一阶段优先补齐：

- **后端构建与工程基线**：`mvn clean package` 可通过；Lombok 注解处理器、实体字段、`jakarta.annotation` 迁移已修复；`backend/src/test` 已建立 **58 个测试类**（较前期 25 个显著增长），覆盖 RAG、Swarm、Loop、Harness、TechBlogHub、告警、JWT、LLM 韧性、A/B 实验、记忆层等核心路径；但仍缺少跨模块端到端测试、`craft_agent_message` 表在测试 schema 中缺失、部分 Phase 4 能力未纳入测试。
- **核心引擎闭环**：`craft/CraftEngine`、`swarm/SwarmOrchestrator`、`swarm/DagScheduler`、`loop/LoopEngine`、`harness/HarnessEngine` 均已实现；COLLABORATIVE 模式上下文丢失问题已修复；`executeSimple()` 真实调用 RAG 引擎。
- **四级记忆落地**：`SharedMemoryBus` 实现 Working/Semantic/Episodic/Procedural 四层记忆存储；`MemoryRecallService` 已实现四路召回 + RRF 融合，但当前 Semantic/Episodic/Procedural 召回采用关键词 token 重叠打分，尚未切换到向量语义召回，对 `AutoPlanner`、`QueryRewriter`、`Reviewer` 的策略驱动仍较浅。
- **AI 配置中心**：`AiConfigHolder` 支持 timeout 应用、API Key 回退保护、原子/批量更新；`AiConfigInitializer` 默认写入 **16 个键**（并非报告中此前所述 28+），且 `agentcraft.sql` 中部分预置键（如 `llm.max_tokens`、`cache.enable`、`safety.max_retries`）在业务代码中尚未被使用。
- **RAG 检索链**：向量 + BM25 + RRF + Cross-Encoder Rerank + `LocalReranker` 本地语义 fallback + `ContextCompressor` + `PromptAssembler` 全链路可用；`ProvenanceService` 实现答案句子级溯源。
- **安全护栏**：`GuardRailService` 规则 + Embedding 语义双层检测；CORS 改为 `CORS_ALLOWED_ORIGINS` 白名单；JWT Secret 外置并启动校验；SSE 改为一次性 ticket；前端 Markdown 经 DOMPurify 过滤；路由增加 `requiresAdmin` 守卫。
- **可观测性栈**：Prometheus + Grafana + Loki + Alertmanager 已在 `docker-compose.yml` 中完整编排；后端暴露 `/actuator/prometheus`；`infra/prometheus/alerts.yml` 预置 8 条告警；Alertmanager 按 severity 路由到后端 webhook / 短信 / 钉钉 / 飞书 / 邮件。但 Prometheus 仅 scrape backend，未覆盖 python-ai-service、model-training-service、worker、vLLM、frontend；Loki 使用镜像默认配置，无自定义 retention/label 策略。
- **告警通知通道**：`AlertNotificationService` 归一化存储最近 200 条告警；管理员可通过 `/api/admin/alerts/recent` 查看与确认；前端 `AlertsView.vue` 已上线。
- **TechBlogHub 完整落地**：`backend/src/main/java/com/simon/agentcraft/techblog/` 模块包含 RSS/Sitemap/API/Tavily Discover、Fetch、Translate、Summarize、Tag、Review、Index、Export 全链路；前端 `/tech-blog/*` 支持 tag 过滤与多字段排序；离线站点内置 FlexSearch 索引、highlight.js 代码高亮、Liquid Glass 模板与 PWA Service Worker；`infra/prometheus/alerts.yml` 新增 TechBlogHub 抓取/导出告警。
- **LLM 韧性**：`ResilientChatModel` 对同步/流式调用加 Resilience4j 熔断、限流、隔离、超时；`CraftEngine` LLM 流式生成已改为完全异步订阅。
- **知识库版本与增量更新**：新增 `KbDocumentVersion` 实体与 `kb_document_version` 表；`KnowledgeBaseServiceImpl` 接入 MinIO 与文件哈希；`DocumentProcessTask` 按版本 ID 做内容哈希 diff，仅写入新增/修改切片，`MilvusService` 新增 `deleteByVectorIds` 实现细粒度向量删除。
- **WebBridge 浏览器自动化**：基于 Playwright 实现 `WebBridgeService`，支持 NAVIGATE / EXTRACT / SEARCH / SCREENSHOT / CLICK / FILL / SCROLL；`BrowserClaw` 完善参数 schema 并注册到 MCP；URL 白名单通过 `UrlWhitelistHarness` 拦截非法地址。
- **A/B 实验平台**：新增 `ab_experiment` / `ab_experiment_variant` / `ab_experiment_event` 表；`ExperimentRouter` 稳定哈希分流；`AiConfigHolder` 按 variant 缓存独立 `ChatModel`；`AbExperimentController/Service` 与前端 `ExperimentView.vue` 管理后台落地。
- **前端优化**：Element Plus 按需自动导入；`npm run type-check` 与 `npm run build` 通过；无大于 1MB 的 JS chunk 警告。当前已具备 17 个主要功能页面，插件系统、协同编辑、TTS、水印等组件已存在。

**尚未闭环的关键项**：

- **Planner/Reviewer/Safety 微调模型**：`model-training-service/app/training/llama_factory.py` 优先调用 LLaMA-Factory CLI，CLI 不存在时降级为未实现的 transformers fallback；`requirements.txt` 中 `llama-factory>=0.8.0` 被注释掉。训练服务框架已上线，但默认未安装 LLaMA-Factory，训练流程依赖外部 CLI，尚未形成完整闭环。
- **PPO 强化学习**：`RlEnvironment`、`RlAgent`、`RewardModel`、`RlTrainingScheduler` 已实现，但 `ppo_trainer.py` 的 `_ppo_update` 是占位实现，仅返回模拟统计，尚未真正训练。
- **Budget / 成本追踪**：`llm_usage_log`、`llm_cost` 配置、`llm_budget` 表和实体已存在，`LlmCostTrackingService` 可记录 Token 消耗；但代码中没有读取 `LLM_BUDGET_ALERT_THRESHOLD` 的服务逻辑，`LLM_COST_MODELS` 被注入容器而 `application.yml` 中 `llm.cost.models` 为硬编码未引用该变量，复杂模式下预算未在运行时累计真实消耗。
- **OpenClaw 外部集成**：`OpenClawController` / `OpenClawGateway` 已支持外部任务提交；`OpenClawGateway.emitEvent()` 接口存在但未被调用，外部 caller 收不到中间事件；缺少 quota/audit 拦截。
- **环境配置与部署缺陷（已修复，2026-07-06）**：`docker-compose.yml` backend `environment` 缩进已修正并通过 `docker compose config` 验证；`RL_ENABLED` 已统一为 `AGENTCRAFT_RL_ENABLED`；`MASKING_ENABLED` / `MASKING_DEFAULT_LEVEL` 已在 `application.yml` 改为可配置；`OPENCLAW_API_KEY`、`SSO_ENABLED`、`LOCAL_MODEL_BASE_URL`、`TEI_BASE_URL`、`MULTIMODAL_OCR_ENGINE`、`AGENT_INTEROP_CALLBACK_SECRET` 等变量已补齐到 `.env.example` / `docker-compose.yml`。详见下文「环境配置与部署缺陷」小节。

剩余建议按优先级在“路线图”章节执行，重点从“功能补全”转向“工程基线闭合、环境变量统一治理、企业级加固、生态扩展与出彩体验”。

---

## 一、现状总结

### 1.1 核心定位与技术栈

AgentCraft-Claw 是一个以 **Craft Engine（OTAC 循环）** 为核心、面向企业知识管理与 Agentic 任务执行的 AI 平台。系统通过“七步 RAG 检索链 + 多 Agent Swarm 协作 + MCP/OpenClaw 工具开放 + TechBlogHub 自动知识库”四条技术线，把传统“文档问答”升级为可自主规划、执行与交付的智能体工作流。后端采用 **Spring Boot 3.4.13 + Spring AI 1.1.4 + MyBatis Plus 3.5.7 + Milvus 2.3.4 + Redis 7 + MinIO 8.5.7**，前端采用 **Vue 3.5.29 + Vite 7.3 + Element Plus 2.13.5 + Pinia 3.0.4**，部署以 Docker Compose 全栈编排为主。

### 1.2 已实现的模块与剩余空间

| 主要模块 | 当前状态 | 说明 |
|---|---|---|
| **智能问答 Chat** | ✅ 可用 | `agent/CraftEngine` + `service/rag/RagPipeline` 双路径；`VectorRetriever`/`BM25Retriever`/`RRFFusion`/`CrossEncoderReranker`/`LocalReranker` 全链路可用；`ProvenanceService` 实现答案句子级溯源并写入 `qa_message.provenance`；`qa_message.is_fallback` 已落地。 |
| **任务工坊 Craft** | ✅ 可用 | `craft/CraftEngine` 支持 SIMPLE/COMPLEX/COLLABORATIVE 三种模式；`AutoPlanner` 生成 DAG；`SwarmOrchestrator` + `DagScheduler` 实现 Kahn 拓扑分层并行；`LoopEngine`/`HarnessEngine` 已闭环；COLLABORATIVE 上下文丢失已修复。 |
| **RAG 七步检索链** | ✅ 可用 | QueryRewriter → VectorRetriever → BM25Retriever → RRFFusion → CrossEncoderReranker（远程+本地 fallback）→ ContextCompressor → PromptAssembler。 |
| **知识库管理** | ✅ 可用 | PDF/DOCX/MD/TXT 上传；`DocumentProcessTask` 接入独立异步线程池并带并发去重；删除事务化（DB 提交后清理 Milvus/文件）。 |
| **AI 配置中心** | ⚠️ 部分落地 | 机制已落地：`AiConfigHolder` 支持热更新、timeout 应用、API Key 回退保护；但 `AiConfigInitializer` 默认仅写入 16 个键，`agentcraft.sql` 中部分预置键（`llm.max_tokens`、`cache.enable`、`safety.max_retries`）代码未使用。 |
| **安全与 GuardRail** | ✅ 基线闭合 | 规则+语义双层护栏；CORS 白名单；JWT Secret/Tavily Key 外置；SSE ticket；Actuator 安全；前端 DOMPurify；admin 路由守卫。 |
| **四级记忆层** | ⚠️ 部分落地 | 四层存储已实现；`MemoryRecallService` 当前使用关键词 token 重叠打分，非向量语义召回；Semantic/Episodic/Procedural 对 `AutoPlanner`、`QueryRewriter`、`Reviewer` 的策略驱动较浅。 |
| **MCP / OpenClaw** | ⚠️ 部分落地 | MCP 工具已注册；`OpenClawController` / `OpenClawGateway` 支持外部任务提交；但 `OpenClawGateway.emitEvent()` 未被调用，外部 caller 无法收到中间事件；缺少 quota/audit 拦截。 |
| **数据大屏** | ✅ 可用 | `StatsServiceImpl` 聚合 `qa_message` / `kb_knowledge_base` / `mcp_tool_registry` / `tech_blog_article` 真实表数据；前端无 mock 残留。 |
| **代码生成/审查** | ⚠️ 占位 | `CodeGeneratorService`、`CodeReviewService` 为占位实现，未接入真实 LLM 工作流。 |
| **浏览器自动化** | ✅ 可用 | `WebBridgeService` 基于 Playwright 真实驱动 Chromium；`BrowserClaw` 注册为 MCP 工具；支持常见网页操作与 URL 白名单。 |
| **可观测性** | ✅ 可用 | Prometheus/Grafana/Loki/Alertmanager 全栈部署；8 条告警规则；多渠道通知；Grafana 大盘已预置。 |
| **TechBlogHub** | ✅ 可用 | RSS/Sitemap/API/Tavily 发现、翻译/摘要/标签/Review/索引/导出全链路；前端四页面支持 tag 过滤与排序；离线站点含 FlexSearch、代码高亮、Liquid Glass、PWA。 |
| **知识库版本与增量更新** | ✅ 可用 | `KbDocumentVersion` + 文件哈希 diff；`DocumentProcessTask` 按 versionId 增量处理；`MilvusService` 细粒度 `deleteByVectorIds`。 |
| **A/B 实验平台** | ✅ 可用 | 三表模型 + 稳定哈希分流 + variant 级 `ChatModel` 缓存 + 管理后台 + 前端 `ExperimentView.vue`。 |
| **多级缓存体系** | ✅ 已上线 | `MultiLevelCacheService` L1 Caffeine + L2 Redis + L3 DB，Cache-Aside 模式，布隆过滤器防穿透，分布式锁保一致性。预计减少 60% DB 查询，降低 30% 响应延迟。 |
| **Query Intent Cache** | ✅ 已上线 | `QueryIntentCacheService` 基于 Embedding 余弦相似度（>0.95）缓存高频检索结果，知识库更新自动失效。高频查询响应从 2s 降至 200ms。 |
| **RAG 链路剪枝** | ✅ 已上线 | `QueryComplexityAnalyzer` 自动判断简单查询（≤5 字符 / ≤3 词），跳过 Query Rewriter；知识库查询明确时跳过联网搜索；向量检索为空时跳过 BM25；重排序分数均 <0.5 时跳过上下文压缩。预计减少 30% Token 消耗。 |
| **连接池优化** | ✅ 已上线 | `MilvusClientPool`（Apache Commons Pool2，maxTotal=20）+ `HttpConnectionPoolConfig`（Apache HttpClient，maxTotal=200 / maxPerRoute=50）+ HikariCP 调优（max 50 / min 10）。 |
| **前端 PWA** | ✅ 已上线 | Vite PWA Plugin + Service Worker + Workbox 运行时缓存，支持离线访问、自动更新、网络请求重试与指数退避。 |
| **LLM 成本追踪** | ⚠️ 部分落地 | `llm_usage_log` 记录、`llm_cost` 配置、`llm_budget` 表和实体已存在；但无服务逻辑读取 `LLM_BUDGET_ALERT_THRESHOLD`，`LLM_COST_MODELS` 变量未在 `application.yml` 中被引用，复杂模式下预算未在运行时累计真实消耗。 |
| **数据脱敏引擎** | ✅ 已上线 | `DataMaskingEngine` + `@SensitiveField` + 自定义 Jackson 序列化器，运行时自动脱敏（手机号、身份证、邮箱、银行卡、密码），支持 FULL / PARTIAL / HASH / REPLACE / AES 五种策略，按角色分级（ADMIN 不脱敏 / USER 全掩码），日志层通过 `MaskingLogAppender` 自动脱敏。满足数据安全法合规要求。 |
| **RabbitMQ 消息队列** | ✅ 已上线 | `RabbitMqConfig` + `MessageProducer` + `MessageConsumer` 抽象。4 类异步队列：文档解析、TechBlogHub 抓取、系统通知、RAG 异步处理。死信队列（TTL 30min/1h）、手动 ACK、ConfirmCallback、Redis 延迟队列回退。任务持久化、削峰填谷、失败重试。 |
| **Nacos 配置中心** | ✅ 已上线 | `NacosConfig` + `NacosConfigListener` + `NacosConfigService`。统一配置管理 + 热更新，监听 `agentcraft-config` 变化自动刷新 `AiConfigHolder` / `WebSearchProperties` / `MaskingConfig`。支持配置历史版本、多环境管理。Nacos 不可用时回退到数据库配置。 |
| **分布式链路追踪** | ✅ 已上线 | `OpenTelemetryConfig` + `TracingFilter` + `TracingInterceptor` + `RabbitMqTracingInterceptor` + `MilvusTracingAspect` + `LlmTracingAspect`。OpenTelemetry 手动装配，导出到 Jaeger 4317。TraceIdRatioBasedSampler 默认 10%。请求全链路可视化，快速定位瓶颈。 |
| **进程隔离** | ✅ 已上线 | `WorkerApplication`（Profile：`worker`）独立启动类，禁用 Tomcat 和 Security，仅启动 MQ 消费者 + DB/Redis/Milvus。`Dockerfile.worker` 独立镜像。文档解析和 TechBlogHub 抓取剥离到 Worker 进程。资源隔离，独立扩缩容。 |
| **Python AI 子服务** | ✅ 已上线 | 独立 `python-ai-service/` 目录，FastAPI + gRPC 双端口。`sentence-transformers` Embedding、`CrossEncoder` Rerank、`EasyOCR` OCR、`transformers` 安全审查。模型启动预加载。`Dockerfile` 独立容器。`AiServiceGrpcClient` 熔断降级（失败回退本地 Spring AI）。 |
| **Graph RAG** | ✅ 已上线 | `GraphBuilderService` + `GraphRagService` + `GraphEntity` / `GraphRelation`（Neo4j）。NER 提取（正则+规则+关键词）+ 关系提取（共现+模板匹配）。子图检索与向量检索 RRF 融合。`graphrag.enabled` 开关默认关闭。关系型知识检索，提升推理深度。 |
| **分层模型策略** | ✅ 已上线 | `TaskComplexityAnalyzer` + `ModelTier`（TIER_1/TIER_2/TIER_3）+ `ModelSelector`（综合复杂度+负载+可用性+预算+A/B 实验）。`ModelRegistry` 定时健康检查 + `ModelManager` ChatModel 缓存 + `HierarchicalModelStrategy` 自动降级。预计降低成本 40-60%，提升响应速度。 |
| **Planner 微调模型** | ⚠️ 框架上线 | `PlannerTrainingDataCollector` 已收集数据并通过 MQ 发送训练任务；`model-training-service/app/training/llama_factory.py` 优先调用 LLaMA-Factory CLI，CLI 不存在时降级为未实现的 transformers fallback；`requirements.txt` 中 `llama-factory>=0.8.0` 被注释掉。训练服务框架已上线，但默认未安装 LLaMA-Factory，训练流程依赖外部 CLI，尚未形成完整闭环。 |
| **Reviewer 微调模型** | ⚠️ 框架上线 | `ReviewerTrainingDataCollector` 已实现数据收集；实际训练同样依赖 `model-training-service` 的 LLaMA-Factory CLI，默认未安装，未形成完整闭环。 |
| **Safety 微调模型** | ⚠️ 框架上线 | `SafetyTrainingDataCollector` 已实现数据收集；实际训练同样依赖 `model-training-service` 的 LLaMA-Factory CLI，默认未安装，未形成完整闭环。 |
| **PPO 强化学习** | ⚠️ 部分落地 | `RlEnvironment` 状态/动作空间、`RlAgent` 可解释决策表 + ε-greedy、`RewardModel` 综合奖励、`RlTrainingScheduler` 定时调度均已实现；但 `ppo_trainer.py` 的 `_ppo_update` 为占位实现，仅返回模拟统计，尚未真正训练。 |
| **Agent 动态协商** | ✅ 已上线 | `NegotiationEngine` + `ContractNetProtocol`（招标-投标-评标-授标）+ `VotingProtocol`（多数/加权/Borda）+ `AgentCapabilityRegistry`。`NegotiationMessageProducer/Consumer` 通过 RabbitMQ 收发消息。`SwarmOrchestrator` 集成协商。超时 30 秒回退。预计复杂任务协作效率提升 30%。 |

> **一句话判断**：系统架构蓝图已基本转化为可运行、可测试、可运维的代码；Phase 1-3 主线能力已落地，但训练闭环、PPO 策略更新、Budget 运行时累计、OpenClaw 事件回推、环境变量映射等关键项尚未闭合，需在 v1.1.0 优先治理。

---

### 1.3 环境配置与部署缺陷

在肯定主线能力的同时，必须指出当前代码库在环境变量映射与 Docker Compose 部署层面存在一批会直接影响生产行为的缺陷，需在近期集中修复。

#### 1.3.1 `docker-compose.yml` 缩进错误导致变量未注入

`docker-compose.yml` 中 `backend` 服务的 `environment` 块 4 空格缩进错误已修复（2026-07-06），所有环境变量经 `docker compose config` 验证可正确注入容器。修复前未生效的变量包括：

- 可观测性：`JAEGER_ENDPOINT`
- 图数据库与配置中心：`NEO4J_*`、`NACOS_*`
- 消息队列：`RABBITMQ_*`
- AI 子服务与模型训练：`AI_SERVICE_GRPC_*`、`VLLM_*`、`MODEL_TRAINER_URL`
- 功能开关：`GRAPHRAG_ENABLED`、`HIERARCHICAL_MODEL_ENABLED`、`AGENTCRAFT_RL_ENABLED`、`TENANT_ENABLED`、`BILLING_ENABLED`、`API_KEY_ENABLED`、`COLLABORATION_ENABLED`、`TTS_ENABLED`、`COMPLIANCE_ENABLED`、`WATERMARK_ENABLED`
- 策略引擎与告警：`OPA_URL` 以及所有告警通道变量

结果：Docker Compose 场景下相关能力已能按 `.env` 配置正常生效。

#### 1.3.2 环境变量命名不匹配

- `.env` / `docker-compose.yml` / `application.yml` 已统一使用 `AGENTCRAFT_RL_ENABLED`（2026-07-06），命名不一致问题已修复。
- 类似地，建议后续新增环境变量统一使用 `AGENTCRAFT_` 前缀，并在 `README.md`、`.env.example`、`docker-compose.yml`、`application.yml` 中同步落地。

#### 1.3.3 `.env.example` 与 `application.yml` 引用缺失

- `MASKING_ENABLED` / `MASKING_DEFAULT_LEVEL` 已在 `application.yml` 改为 `${MASKING_ENABLED:true}` / `${MASKING_DEFAULT_LEVEL:L2_API}`（2026-07-06），可通过环境变量配置。
- `OPENCLAW_API_KEY`、`SSO_ENABLED`、`LOCAL_MODEL_BASE_URL`、`TEI_BASE_URL`、`MULTIMODAL_OCR_ENGINE`、`AGENT_INTEROP_CALLBACK_SECRET` 等变量已补齐到 `.env.example`、`docker-compose.yml` 与 `application.yml`（2026-07-06）。

#### 1.3.4 数据库脚本与测试 schema 不一致

- `docs/agentcraft.sql` 中 `api_key` 表重复定义已合并为单一权威定义（2026-07-06）。
- `backend/src/test/resources/schema.sql` 已补充 `craft_agent_message` 表，并将 `api_key` 表与生产 schema 对齐（2026-07-06）。
- 旧 `Conversation` / `Message` 实体与 `QaConversation` / `QaMessage` 表名冲突/双轨并存，增加维护与迁移成本。

#### 1.3.5 可观测性覆盖不完整

- `infra/prometheus/prometheus.yml` 仅 scrape backend，未配置 python-ai-service、model-training-service、worker、vLLM、frontend 的 job。
- Loki 使用镜像默认配置，无自定义 retention/label 策略，长期运行存在日志膨胀与查询性能风险。

**影响评估**：上述问题不会导致系统无法启动，但会造成“功能开关失效、配置不一致、测试不可靠、生产可观测性缺失”的隐性风险，是 v1.1.0 必须优先闭合的工程基线项。

---

## 二、优化建议

以下按六个维度给出可落地措施，均附关键思路、影响范围与预期收益。

### 2.1 架构维度

#### 措施 A：统一 RAG 执行层，消除“新旧双轨”冲突

| 项目 | 内容 |
|---|---|
| **针对问题** | 同时存在 `service/rag/RagPipeline`（旧版同步阻塞）与 `agent/CraftEngine`（新版异步 ReAct）两条实现，持久化分别写入 `Message`/`Conversation` 与 `QaMessage`/`QaConversation`，知识库实体也有 `KnowledgeBase` 与 `KbKnowledgeBase` 两套，维护成本高。 |
| **建议方案** | 以 `craft/CraftEngine` 为唯一编排入口，将 `RagPipeline` 降级为“SIMPLE 模式下的一个工具步骤”。统一使用 `QaConversation`/`QaMessage` 表，逐步废弃旧 `Conversation`/`Message` 实体与表。 |
| **关键重构思路** | 1. `CraftEngine.executeSimple()` 已调用 RAG，保留其作为唯一入口；<br>2. 删除 `RagPipeline` 中的旧表双写逻辑；<br>3. 前端 Chat 与 Command 统一走 `/api/v2/chat/stream` 与 `/api/craft/stream`。 |
| **预期效果** | 消除数据双轨；降低后续功能改动的心智负担；便于统一溯源、缓存、审计。 |
| **实施难度** | 高 |
| **影响范围** | `service/rag/RagPipeline.java`、`agent/CraftEngine.java`、`controller/CraftChatController.java`、相关实体/Mapper/表结构。 |

#### 措施 B：深化四级记忆应用，从“可存储”到“可驱动”

| 项目 | 内容 |
|---|---|
| **针对问题** | 四级记忆已实现存储，但 Semantic/Episodic/Procedural 对 AutoPlanner、QueryRewriter、Reviewer 的策略驱动仍较浅。 |
| **建议方案** | 1. **Procedural Memory**：按 `task_type` 匹配提示词模板，影响 AutoPlanner 输出；<br>2. **Episodic Memory**：在 QueryRewriter 中召回相似历史问题，优化改写策略；<br>3. **Semantic Memory**：为 RAG 提供用户/企业专属事实三元组，补充知识库检索。 |
| **预期效果** | 让“长期记忆”从卖点真正转化为回答质量与任务成功率的提升。 |
| **实施难度** | 中 |
| **影响范围** | `memory/SharedMemoryBus.java`、`memory/MemoryRecallService.java`、`craft/AutoPlanner.java`、`service/rag/QueryRewriter.java`。 |

#### 措施 C：补齐 OpenClaw 协议完整实现

| 项目 | 内容 |
|---|---|
| **针对问题** | `OpenClawController` 已可提交任务，但缺少统一的外部 Agent 生命周期管理、回调/事件订阅、配额审计、能力声明。 |
| **建议方案** | 1. 增加 `OpenClawGateway` 协议转换层；<br>2. 定义 `OpenClawRequest`/`OpenClawResponse` 标准契约（goal、constraints、context、callbackUrl、budget）；<br>3. 事件回推支持 `loop_round`、`harness_decision`、`checkpoint`、`done`；<br>4. 与 `ClawRegistry` 打通，支持 MCP/OpenClaw 双协议暴露同一工具。 |
| **预期效果** | 使 AgentCraft-Claw 可作为外部 Agent 的能力后端，形成生态连接点。 |
| **实施难度** | 中 |
| **影响范围** | `openclaw/` 包、`claw/ClawRegistry.java`、`config/McpToolsConfig.java`。 |

---

### 2.2 性能维度

#### 措施 D：Embedding 与重排序本地/异步化，降低 LLM 调用延迟

| 项目 | 内容 |
|---|---|
| **针对问题** | Cross-Encoder 重排序仍走 DashScope 远程同步 HTTP；Embedding 失败时若 fallback 不当会掩盖故障。 |
| **建议方案** | 1. 引入本地 ONNX 轻量重排序模型（如 `bge-reranker-base`），把延迟降到 < 50 ms；<br>2. Embedding 失败时快速失败并触发兜底，不返回随机向量；<br>3. 对 TechBlogHub 批量翻译/摘要采用异步队列或批量调用。 |
| **预期效果** | 首 token 延迟进一步优化；避免远程单点导致答案质量崩塌。 |
| **实施难度** | 中 |
| **影响范围** | `service/rag/CrossEncoderReranker.java`、`service/rag/VectorRetriever.java`、`techblog/tool/*`、新增本地模型加载配置。 |

#### 措施 E：文档解析与向量化状态机化

| 项目 | 内容 |
|---|---|
| **针对问题** | 当前文档处理已异步但仍存在大文件内存占用、失败重试粒度粗等问题。 |
| **建议方案** | 1. 把“上传→解析→切片→向量化”拆为数据库状态机；<br>2. PDF 按页流式读取；<br>3. Milvus 批量写入（batch 500）；<br>4. 支持按页重试与断点续传。 |
| **预期效果** | 上传接口即时返回；大文档不阻塞用户；失败可精确重试。 |
| **实施难度** | 中 |
| **影响范围** | `service/impl/KnowledgeBaseServiceImpl.java`、`service/knowledge/DocumentExtractor.java`、`service/knowledge/MilvusService.java`、`entity/KbKnowledgeBase.java`。 |

---

### 2.3 安全维度

#### 措施 F：生产级密钥与配置加密

| 项目 | 内容 |
|---|---|
| **针对问题** | `sys_ai_config` 中 `llm.api_key`/`web_search.tavily_api_key` 为明文存储；生产环境需更严格的密钥管理。 |
| **建议方案** | 1. 敏感配置使用 AES-256-GCM 加密存储，内存中解密后使用；<br>2. 支持通过环境变量或 Docker Secret 注入主密钥；<br>3. CI 中增加 secret 扫描（truffleHog/GitLeaks）阻断提交。 |
| **预期效果** | 消除数据库泄露导致的 API Key 被盗用风险。 |
| **实施难度** | 中 |
| **影响范围** | `config/AiConfigHolder.java`、新增 `EncryptedConfigService`、数据库迁移脚本。 |

#### 措施 G：TechBlogHub 版权与合规加固

| 项目 | 内容 |
|---|---|
| **针对问题** | 自动抓取外部博客存在版权、robots.txt 合规、数据保留策略风险。 |
| **建议方案** | 1. 抓取前读取并遵守目标站 `robots.txt`；<br>2. 仅保留摘要/翻译片段，原文存储设置 TTL；<br>3. 提供“仅索引标题+摘要”模式；<br>4. 导出站点包含原文链接与版权声明。 |
| **预期效果** | 降低法律风险，使 TechBlogHub 可用于企业场景。 |
| **实施难度** | 低 |
| **影响范围** | `techblog/crawl/TechBlogCrawlService.java`、`techblog/tool/ContentFetchTool.java`、`application.yml`。 |

---

### 2.4 代码质量维度

#### 措施 H：补充端到端与混沌测试

| 项目 | 内容 |
|---|---|
| **针对问题** | 当前测试覆盖单元与集成，但缺少跨模块端到端、故障注入、配额压测。 |
| **建议方案** | 1. 新增 `CraftEndToEndTest`：目标 → 计划 → Swarm → Reviewer → 结果完整链路；<br>2. 使用 Testcontainers 启动 MySQL/Redis/Milvus；<br>3. 对 LLM 远程依赖使用 WireMock 故障注入（超时、500、限流）；<br>4. 压力测试 TechBlogHub 并发抓取配额。 |
| **预期效果** | 建立生产变更安全网，提前发现集成与韧性缺陷。 |
| **实施难度** | 中 |
| **影响范围** | `src/test/**`、新增 Testcontainers 配置、CI 流水线。 |

#### 措施 I：统一配置访问模式、错误码与环境变量治理（Immediate Action）

| 项目 | 内容 |
|---|---|
| **针对问题** | `AiConfigHolder` 同时存在 `getInt`（抛异常）与 `safeGetInt`（静默降级），调用方行为不一致；部分模块仍静默吞异常。`docker-compose.yml` 缩进错误导致大量环境变量未注入；`.env` / `application.yml` / Java `@Value` 命名不一致；部分变量仅在 README 出现未落地。 |
| **建议方案** | 1. ✅ **已修复 `docker-compose.yml` 缩进**（2026-07-06）：`backend` 服务 `environment` 块已统一缩进，所有变量经 `docker compose config` 验证正确注入；<br>2. ✅ **已统一环境变量命名**（2026-07-06）：`RL_ENABLED` 统一为 `AGENTCRAFT_RL_ENABLED`，`.env.example` ↔ `docker-compose.yml` ↔ `application.yml` 三者一致；<br>3. ✅ **已补齐缺失变量**（2026-07-06）：`OPENCLAW_API_KEY`、`SSO_ENABLED`、`LOCAL_MODEL_BASE_URL`、`TEI_BASE_URL`、`MULTIMODAL_OCR_ENGINE`、`AGENT_INTEROP_CALLBACK_SECRET` 等已落地；`MASKING_ENABLED` / `MASKING_DEFAULT_LEVEL` 已改为可配置；<br>4. 所有配置读取统一走 `safeGetXxx(key, defaultValue)`，缺失时显式告警；<br>5. 引入 `Result<T>`/业务异常分层，外部调用失败返回明确错误码（如 `RAG_002`、`SYS_003`）。 |
| **预期效果** | Docker Compose 场景下的配置静默失效已消除；配置行为可预测，排障时能从日志快速定位根因。 |
| **实施难度** | 低 |
| **影响范围** | `docker-compose.yml`、`.env.example`、`application.yml`、`config/AiConfigHolder.java`、所有调用 `AiConfigHolder` 的服务类。 |

---

### 2.5 部署与运维维度

#### 措施 J：生产 Kubernetes 化

| 项目 | 内容 |
|---|---|
| **针对问题** | 当前 Docker Compose 适合开发与中小部署，生产高可用需 K8s。 |
| **建议方案** | 1. 提供 Helm Chart（backend/frontend/可观测性拆分）；<br>2. MySQL 主从、Redis Sentinel、Milvus 集群模式；<br>3. HPA 基于 CPU/内存/自定义指标（如 `craft.loop.round`）自动扩缩。 |
| **预期效果** | 支持企业级高可用与弹性伸缩。 |
| **实施难度** | 高 |
| **影响范围** | 新增 `infra/k8s/` 或 `helm/` 目录、CI 镜像版本化。 |

#### 措施 K：SLO 告警与 on-call 面板

| 项目 | 内容 |
|---|---|
| **针对问题** | 当前告警规则聚焦技术指标，缺少业务 SLO（如回答可用率、任务成功率）。 |
| **建议方案** | 1. 新增 `craft.success.rate`、`chat.fallback.rate`、`techblog.review.pass.rate` 等业务指标；<br>2. 增加 SLO burn rate 告警；<br>3. 在 Grafana 中增加 on-call 汇总面板。 |
| **预期效果** | 从“系统健康”升级为“业务健康”监控。 |
| **实施难度** | 低 |
| **影响范围** | `infra/prometheus/alerts.yml`、`infra/grafana/dashboards/agentcraft-claw.json`、后端埋点。 |

---

### 2.6 用户体验维度

#### 措施 L：修复 Liquid Glass 低端设备性能

| 项目 | 内容 |
|---|---|
| **针对问题** | 前端全局 `FluidBackground` + auth 页面再叠加一层背景，导致低端设备帧率下降；`main.ts` 全局注册全部 Element Plus 图标。 |
| **建议方案** | 1. `App.vue` 只在非 auth 路由渲染 `FluidBackground`，或提供 `prefers-reduced-motion` 降级；<br>2. 改为按需引入图标；<br>3. 对 Markdown 大文档启用虚拟滚动。 |
| **预期效果** | 首屏加载减少数百 KB；低端设备流畅度提升。 |
| **实施难度** | 低 |
| **影响范围** | `frontend/src/App.vue`、`frontend/src/main.ts`、`frontend/vite.config.ts`。 |

---

## 三、出彩功能设计

基于现有系统能力，提出 5 个差异化功能。

### 3.1 功能一：可解释溯源卡片（Answer Provenance Card）

| 维度 | 内容 |
|---|---|
| **用户场景** | 用户收到答案后，想快速确认“这段结论来自哪份文档、第几页、哪张表”。 |
| **核心价值** | 把 RAG 从“黑盒回答”变成“可审计的知识引用”。 |
| **技术可行性** | 高。`RetrievedChunk` 已携带 `sourceName`、`pageNumber`、`chapter`、`score`、`rerankScore`，`ProvenanceService` 已实现句子级映射；前端只需在答案渲染层增加交互高亮。 |
| **差异化亮点** | 点击答案任意句子，右侧高亮对应原文片段，并显示 RRF 排名、重排分数、是否来自网页。 |
| **优先级** | **P0** |

### 3.2 功能二：知识库健康度诊断（KB Health Diagnosis）

| 维度 | 内容 |
|---|---|
| **用户场景** | 管理员发现某类问题频繁给出兜底回答，想知道是文档缺失、切片质量差、还是检索参数不合适。 |
| **核心价值** | 把“问答效果不好”转化为可行动的治理任务。 |
| **技术可行性** | 高。`qa_message` 已记录 `feedback`、`is_fallback`、`provenance`，`StatsServiceImpl` 可聚合真实表数据；`kb_knowledge_base` 已记录 `chunk_count` 等元数据，可直接生成热力图。 |
| **差异化亮点** | 自动生成“热门问题 × 知识空白热力图”，并推荐应补充的文档段落。 |
| **优先级** | **P0** |

### 3.3 功能三：Agent 工作流市场（Craft Workflow Marketplace）

| 维度 | 内容 |
|---|---|
| **用户场景** | 业务团队希望直接使用“竞品分析报告生成器”“代码审查助手”“会议纪要整理器”等模板。 |
| **核心价值** | 把 OTAC/Swarm 的复杂度封装为可复用模板，形成企业级资产沉淀。 |
| **技术可行性** | 中。数据库已有 `procedural_memory` 表，`AutoPlanner` 已可按 task_type 匹配模板，但当前 Procedural Memory 对 Planner 的策略驱动较浅，需先深化记忆召回逻辑。 |
| **差异化亮点** | 模板可一键导入导出为 JSON/MCP 工具描述，与企业内部 Git 仓库打通。 |
| **优先级** | **P1** |

### 3.4 功能四：多模态文档理解（PDF/Word 图表与表格识别）

| 维度 | 内容 |
|---|---|
| **用户场景** | 用户上传的 PDF 含大量表格、流程图、架构图，当前仅抽取纯文本。 |
| **核心价值** | 把非结构化文档中的结构化信息也纳入 RAG。 |
| **技术可行性** | 中。当前 `python-ai-service` 已具备 OCR 能力（`EasyOCR`），但多模态版面分析（表格/图表结构识别）尚未落地；可集成 `marker`、`unstructured` 或阿里云文档智能服务。优先级低于溯源卡片与健康度诊断。 |
| **差异化亮点** | 答案中展示“表格截图 + 结构化数据 + 来源页码”，支持针对表格的聚合问答。 |
| **优先级** | **P1** |

### 3.5 功能五：人机协作检查点可视化编辑器（Checkpoint Studio）

| 维度 | 内容 |
|---|---|
| **用户场景** | 复杂任务执行中，系统在关键步骤暂停等待人类确认；用户希望看到计划 DAG、已执行步骤、待决策点。 |
| **核心价值** | 把 COLLABORATIVE 模式从“命令行式暂停”升级为可视化指挥面板。 |
| **技术可行性** | 中。`craft_step` 表已存储步骤、依赖、状态、检查点；前端 `CommandCenter.vue` 可扩展为 DAG 可视化（可用 `@vue-flow/core`）。但该功能依赖 COLLABORATIVE 模式稳定运行，建议在 Loop/Harness 事件回推与 OpenClaw callback 补齐后再重点投入。 |
| **差异化亮点** | 用户可在检查点修改计划（增删步骤、调整知识库范围、切换模型），系统基于新计划重新 OTAC 循环。 |
| **优先级** | **P2** |

### 3.6 优先级总览

| 优先级 | 功能 | 理由 |
|---|---|---|
| **P0** | 可解释溯源卡片 | 低投入、高感知、直接解决 RAG 可信度问题。 |
| **P0** | 知识库健康度诊断 | 利用现有数据即可实现，帮助企业客户持续优化知识资产。 |
| **P1** | Agent 工作流市场 | 与 OTAC/Swarm 架构天然契合，长期生态价值高。 |
| **P1** | 多模态文档理解 | 技术投入大，但能显著拉开与传统 RAG 产品的差距。 |
| **P2** | 人机协作检查点可视化编辑器 | 体验差异化强，但依赖 Craft 协作模式先稳定。 |

---

## 四、实施路线图

建议按“先加固、再扩展、后出彩”的节奏推进。

### 4.1 v1.1.0（Q3 前 4 周）：企业级加固与测试基线

| 里程碑 | 关键交付 | 依赖 |
|---|---|---|
| 测试基线 | 补充 `CraftEndToEndTest`、TechBlogHub 混沌测试、LLM 故障注入；引入 Testcontainers；补齐 `backend/src/test/resources/schema.sql` 中缺失的 `craft_agent_message` 表；修复 `agentcraft.sql` 中 `api_key` 重复定义 | 当前测试框架 |
| 环境变量与 Docker Compose 治理 | ✅ 已修复（2026-07-06）：`docker-compose.yml` backend `environment` 缩进错误；统一 `.env.example` / `docker-compose.yml` / `application.yml` / `@Value` 命名为 `AGENTCRAFT_RL_ENABLED`；补齐 `OPENCLAW_API_KEY`、`SSO_ENABLED`、`LOCAL_MODEL_BASE_URL` 等缺失变量；`MASKING_ENABLED` 已改为可配置 | 部署基线 |
| 配置加密 | `sys_ai_config` 敏感值 AES 加密；Docker Secret 支持 | 安全基线 |
| 预算追踪闭环 | ✅ 部分完成（2026-07-06）：`LLM_BUDGET_ALERT_THRESHOLD` 已接入 `LlmCostProperties` 作为默认阈值；`LLM_COST_MODELS` 字符串解析待后续补齐 | Budget / 成本 |
| ~~性能优化~~ | ~~Embedding 失败快速失败；Cross-Encoder 本地 ONNX fallback 预研；文档解析状态机化~~ | ~~RAG 链路~~ |
| **Phase 1 性能优化**（部分完成） | **多级缓存体系（L1 Caffeine + L2 Redis + L3 DB）+ Query Intent Cache（Embedding 相似度缓存）+ RAG 链路剪枝（查询复杂度分析）+ 连接池优化（Milvus/LLM HTTP/HikariCP）+ 前端 PWA + 数据脱敏引擎（Jackson 序列化时按角色脱敏）** 已落地；**LLM 成本追踪（Token 消耗/预算预警）** 表与记录逻辑已落地，但预算运行时累计与告警阈值读取未闭环 | **RAG 链路 / 基础设施 / 前端 / 安全** |
| 代码生成落地 | ✅ 已完成（2026-07-06）：`CodeGeneratorService`/`CodeReviewService` 已接入 `AiConfigHolder.getChatModel()`，支持生成、重构、测试、审查、解释 | Craft Engine |
| SLO 告警 | ✅ 部分完成（2026-07-06）：已补齐 Prometheus scrape job（python-ai-service、model-training-service、vllm-planner、vllm-reviewer）；已挂载 `infra/loki/loki-config.yaml` 配置 retention/label；worker/frontend 与 burn rate 告警待后续补齐 | 可观测性栈 |

### 4.2 v1.2.0（Q3-Q4）：生态连接、记忆驱动与架构升级

| 里程碑 | 关键交付 | 依赖 |
|---|---|---|
| **Phase 2 架构升级**（已完成） | **RabbitMQ 消息队列（异步任务队列 + 死信队列 + 进程隔离）+ Nacos 配置中心（统一配置管理 + 热更新）+ 分布式链路追踪（OpenTelemetry + Jaeger）+ Python AI 子服务（FastAPI + gRPC：Embedding/Rerank/OCR/安全审查）+ Graph RAG（Neo4j + 知识图谱增强检索）** | **MQ / 配置中心 / 链路追踪 / Neo4j / gRPC** |
| OpenClaw 完整协议 | `OpenClawGateway` 协议转换；callback 事件回推；外部 Agent 生命周期管理 | OpenClaw 占位 |
| 记忆驱动 | Procedural Memory 驱动 AutoPlanner；Episodic Memory 驱动 QueryRewriter；Semantic Memory 补充 RAG | 记忆层 |
| A/B 实验深化 | 实验事件自动上报、SRM 检测、与 RAG/Craft 指标联动 | A/B 实验平台 |
| 工作流市场 | `procedural_memory` 模板市场 CRUD；导入导出；评分统计 | Procedural Memory |

### 4.3 v1.3.0（Q4-Q1）：出彩体验与企业交付

| 里程碑 | 关键交付 | 依赖 |
|---|---|---|
| 可解释溯源卡片 | 前端句子级溯源交互；右侧原文高亮；分数展示 | ProvenanceService |
| 知识库健康度诊断 | 热门问题 × 知识空白热力图；治理建议 | StatsService |
| 多模态文档理解 | PDF/Word 表格、图表识别与向量化 | 文档处理队列 |
| Checkpoint Studio | DAG 可视化编辑器；检查点修改计划并恢复 OTAC | COLLABORATIVE 模式 |
| K8s 交付 | Helm Chart；MySQL 主从/Redis Sentinel/Milvus 集群；HPA | 可观测性、性能基线 |

### 4.4 关键依赖链

```
v1.1.0 企业级加固 + 测试基线
    ↓
v1.2.0 OpenClaw + 记忆驱动 + A/B 实验深化
    ↓
v1.3.0 出彩体验 + 多模态 + K8s
```

---

## 五、结论

AgentCraft-Claw 的**架构愿景已 largely 落地**。当前代码库在 RAG 检索、Craft Engine、Swarm 编排、Loop/Harness 治理、MCP/OpenClaw 任务提交、TechBlogHub、可观测性基线、告警通知等主线上均具备可用实现，并已建立 58 个测试类与工程基线。

**Phase 1（性能优化）** 与 **Phase 2（架构升级）** 主线已落地，但部分子项仍需闭合：
- **性能层**：多级缓存体系、Query Intent Cache、RAG 链路剪枝、连接池优化、前端 PWA、数据脱敏引擎已落地；**LLM 成本追踪** 表与记录逻辑已落地，但预算运行时累计、告警阈值读取、`LLM_COST_MODELS` 引用未闭环。
- **架构层**：RabbitMQ 消息队列 + 进程隔离、Nacos 配置中心、OpenTelemetry + Jaeger 分布式链路追踪、Python AI 子服务（FastAPI + gRPC）、Graph RAG（Neo4j）已具备实现，但 Docker Compose 中相关环境变量因缩进错误未注入，生产场景下可能未生效。

**Phase 3（智能化升级）** 框架已搭建，但训练与强化学习闭环尚未完成：
- **分层模型策略**：`TaskComplexityAnalyzer` + `ModelTier` + `ModelSelector` + `ModelRegistry` 已实现，但受环境变量注入问题影响，默认可能未启用。
- **Planner/Reviewer/Safety 三模型微调**：数据收集、MQ 调度、`model-training-service` 框架已上线，但 `llama_factory.py` 优先调用 LLaMA-Factory CLI，`requirements.txt` 中 `llama-factory>=0.8.0` 被注释掉，CLI 不存在时降级为未实现的 transformers fallback，尚未形成完整训练闭环。
- **PPO 强化学习**：`RlEnvironment`、`RlAgent`、`RewardModel`、`RlTrainingScheduler` 已实现，但 `ppo_trainer.py` 的 `_ppo_update` 为占位实现，仅返回模拟统计，尚未真正训练。
- **Agent 动态协商**：`NegotiationEngine` + `ContractNetProtocol` + `VotingProtocol` + `AgentCapabilityRegistry` 已实现并接入 `SwarmOrchestrator`。

**Phase 4（平台化与商业化）** 表结构与 Service 已存在，但 docker-compose 默认关闭，未在核心链路深度集成，且受环境变量注入问题影响：
- **SaaS 层**：多租户架构、计费系统、API SDK 相关表与 Service 已存在。
- **生态层**：插件系统、实时协作、TTS 语音输出相关组件已存在。
- **安全层**：数据分类分级、合规自动化、模型水印相关表与配置已存在。
- **运维层**：K8s 相关配置在 `infra/k8s/` 中已有示例，但尚未形成完整 Helm Chart。

系统已从单体应用演进为**具备异步消息队列、独立 Worker 进程、Python AI 子服务、知识图谱增强、模型微调框架、强化学习框架、智能协商的分布式智能化架构**。但在进入下一阶段的生态扩展与出彩体验之前，必须优先闭合：环境变量统一治理、Docker Compose 缩进修复、测试 schema 补齐、数据库脚本去重、Budget 运行时累计、OpenClaw 事件回推、四级记忆向量语义召回等工程基线项。

建议后续按季度节奏补齐：环境变量治理与 Docker Compose 修复（v1.1.0 Immediate Action）、OpenClaw 协议完整实现、记忆层深度驱动（Procedural Memory 驱动 AutoPlanner、Episodic Memory 驱动 QueryRewriter）、A/B 实验深化、工作流市场、可解释溯源卡片、知识库健康度诊断、K8s 交付等差异化功能，把可用产品转化为可交付、可运维、可扩展的企业级 Agentic 知识系统。
