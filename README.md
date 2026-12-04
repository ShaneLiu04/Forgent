<p align="center">
  <img src="docs/assets/brand/forgent-icon.svg" width="88" alt="Forgent" />
</p>

<h1 align="center">Forgent</h1>

<p align="center">
  <b>把知识，锻造成行动。</b><br/>
  目标驱动的 Agentic 知识工作台 —— 可追溯的 RAG 问答 × 可审计、可人工介入的多步骤任务引擎
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Spring%20Boot-3.4.13-6DB33F?logo=spring-boot" />
  <img src="https://img.shields.io/badge/Vue%203-3.5.29-4FC08D?logo=vue.js" />
  <img src="https://img.shields.io/badge/Spring%20AI-1.1.4-6DB33F?logo=spring" />
  <img src="https://img.shields.io/badge/Milvus-2.3.4-00A3E0?logo=apache" />
  <img src="https://img.shields.io/badge/Java-17-007396?logo=java" />
  <img src="https://img.shields.io/badge/Node-20%2B-339933?logo=node.js" />
  <img src="https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker" />
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-PolyForm%20Strict%201.0.0-red.svg" alt="License: PolyForm Strict 1.0.0" /></a>
  <img src="https://img.shields.io/badge/%E5%95%86%E7%94%A8-%E7%A6%81%E6%AD%A2-critical" alt="禁止商用" />
</p>

<p align="center">
  <img src="docs/assets/brand/hero.jpg" alt="Forgent" width="100%" />
</p>

<p align="center">
  <b>Forgent</b> 以 Craft Engine 为核心，融合多 Agent 协作编排、七步 RAG 检索链、多模态理解、私有化模型部署、MCP 工具生态与 TechBlogHub 自动知识库，让 AI 不只回答问题，而是规划、执行并交付结果；再通过 Skills、笔记、Wiki 与成长画像，把每一次产出沉淀成可复用、可组织、会反哺回答的个人知识体系。
</p>

<p align="center">
  <a href="#产品演示">产品演示</a> •
  <a href="#快速开始">快速开始</a> •
  <a href="#核心能力">核心能力</a> •
  <a href="#架构设计">架构设计</a> •
  <a href="#api-概览">API 概览</a> •
  <a href="#可观测性">可观测性</a> •
  <a href="#许可证">许可证</a>
</p>

> [!IMPORTANT]
> **源码可见，不是开源软件。** 本项目以 [PolyForm Strict License 1.0.0](./LICENSE) 发布：仅允许个人学习、研究等非商业用途；
> **禁止任何商业使用、禁止二次分发、禁止发布修改版本、禁止抄袭/剽窃代码或设计后以自己名义发布。** 公开在 GitHub 上不代表授予任何额外权利。详见 [许可证](#许可证)。

---

## 目录

| 了解项目 | 上手部署 | 深入参考 | 运维与其他 |
|---|---|---|---|
| [产品演示](#产品演示) | [项目结构](#项目结构) | [RAG 七步检索链](#rag-七步检索链) | [可观测性](#可观测性) |
| [架构动画](#架构动画) | [快速开始](#快速开始) | [关键特性详解](#关键特性详解) | [常见问题与故障排查](#常见问题与故障排查) |
| [项目状态](#项目状态诚实声明) | [演示模式](#演示模式无需后端) | [API 概览](#api-概览) | [性能优化与架构演进](#性能优化与架构演进) |
| [亮点速览](#亮点速览) | [新用户配置指南](#新用户配置指南) | [安全特性](#安全特性) | [许可证](#许可证) |
| [核心能力](#核心能力) | [桌面应用](#桌面应用) | [前端设计系统](#前端设计系统) | [致谢](#致谢) |
| [架构设计](#架构设计) | [部署后验证](#部署后验证) | [测试](#测试) | |
| [技术栈](#技术栈) | [配置说明](#配置说明) | | |

---

## 产品演示

> [!NOTE]
> 本节所有 GIF 与截图均为**真实前端界面**，在[演示模式](#演示模式无需后端)下录制：页面、组件与交互逻辑和生产构建完全一致，
> 但数据来自 `frontend/src/demo/` 中的本地模拟数据（界面顶栏始终显示「演示数据」标记）。流式事件严格按后端 SSE 契约回放，
> **不代表任何真实性能数字**。素材由 Playwright + Microsoft Edge 自动录制。

### 智能问答：从提问到句子级溯源

<p align="center"><img src="docs/assets/demo/chat.gif" alt="智能问答" width="100%" /></p>

意图识别 → Query 改写 → 向量 + BM25 召回 → 交叉重排 → 流式生成 → 自纠错，推理步骤实时可见；回答下方的引用胶囊可展开原文切片，「句子级溯源」把每一句话对齐到来源文档，「检索过程」展示召回与融合的每个数字。

### Craft 任务引擎：规划 → 执行 → 交付

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/demo/craft.gif" alt="Craft 自动执行" width="100%" /><br/>
      <b>自动执行</b><br/>
      <sub>目标被拆成带依赖的分层计划，并行层并排展示；完成后给出 OTAC 推理轨迹与 Markdown 交付物</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/demo/hitl.gif" alt="人机协作" width="100%" /><br/>
      <b>人机协作</b><br/>
      <sub>协作模式先出计划并暂停，等待「批准并执行」或「提出修改」（修改意见会触发重新规划）</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/demo/palette.gif" alt="命令面板" width="100%" /><br/>
      <b>⌘K 命令面板与明暗主题</b><br/>
      <sub>键盘直达任意页面与操作；深浅两套主题由同一组设计 token 驱动</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/demo/login.gif" alt="登录" width="100%" /><br/>
      <b>登录与引导</b><br/>
      <sub>品牌面板 + iOS 分段控件；生产环境不预置任何账号，管理员密码只来自环境变量</sub>
    </td>
  </tr>
</table>

### Studio：从产出到沉淀的知识闭环

<p align="center"><img src="docs/assets/demo/studio-skills.gif" alt="Skills 运行并存为笔记" width="100%" /></p>

**Skills 市场 → 运行 → 存为笔记**：按分类筛选内置 Skill，填入示例运行，结果附带知识库引用；点击「存为笔记」后，通知卡片一键跳到新笔记——产出直接进入知识体系。

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/demo/studio-notes.gif" alt="笔记双链" width="100%" /><br/>
      <b>笔记 · [[双链]]</b><br/>
      <sub>点击链接跳转，反向链接面板回到来源；虚线标出尚未创建的链接，点一下即可新建并自动保存</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/demo/studio-wiki.gif" alt="Wiki 知识空间" width="100%" /><br/>
      <b>Wiki 知识空间</b><br/>
      <sub>页面可直接引用笔记与产出（内容与源头同步）；拖拽页面树调整层级和顺序，后端校验防止成环</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/demo/studio-agent.gif" alt="自定义 Agent" width="100%" /><br/>
      <b>自定义 Agent</b><br/>
      <sub>系统提示 + 绑定 Skills + 知识库，配置完立即测试对话，回答带引用来源与耗时</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/demo/studio-growth.gif" alt="成长画像" width="100%" /><br/>
      <b>成长画像</b><br/>
      <sub>切换统计窗口，查看活跃热力图、关注主题、回答质量与知识盲区，生成 AI 洞察并同步到记忆</sub>
    </td>
  </tr>
</table>

### 界面一览

<table>
  <tr>
    <td width="33%"><img src="docs/assets/screens/chat.jpg" alt="智能问答" /><br/><sub><b>智能问答</b> · 引用预览与溯源</sub></td>
    <td width="33%"><img src="docs/assets/screens/craft.jpg" alt="任务指挥" /><br/><sub><b>任务指挥</b> · 分层执行计划</sub></td>
    <td width="33%"><img src="docs/assets/screens/dashboard.jpg" alt="数据大屏" /><br/><sub><b>数据大屏</b> · 浅色主题</sub></td>
  </tr>
  <tr>
    <td width="33%"><img src="docs/assets/screens/knowledge.jpg" alt="知识库" /><br/><sub><b>知识库</b> · 解析状态与版本</sub></td>
    <td width="33%"><img src="docs/assets/screens/mcp.jpg" alt="MCP 工具" /><br/><sub><b>MCP 工具控制台</b> · 调用量与延迟</sub></td>
    <td width="33%"><img src="docs/assets/screens/ai-config.jpg" alt="AI 配置" /><br/><sub><b>AI 配置中心</b> · 模型与检索参数热更新</sub></td>
  </tr>
  <tr>
    <td width="33%"><img src="docs/assets/screens/alerts.jpg" alt="告警中心" /><br/><sub><b>告警中心</b> · Alertmanager Webhook</sub></td>
    <td width="33%"><img src="docs/assets/screens/rag-eval.jpg" alt="RAG 评测" /><br/><sub><b>RAG 评测</b> · 数据集与评测运行</sub></td>
    <td width="33%"><img src="docs/assets/screens/login.jpg" alt="登录" /><br/><sub><b>登录</b> · 品牌面板</sub></td>
  </tr>
</table>

#### Studio 页面

<table>
  <tr>
    <td width="33%"><img src="docs/assets/screens/skills.jpg" alt="Skills 市场" /><br/><sub><b>Skills 市场</b> · 内置 / 我的 · 分类筛选 · Fork</sub></td>
    <td width="33%"><img src="docs/assets/screens/skills-run.jpg" alt="运行 Skill" /><br/><sub><b>运行 Skill</b> · 检索参考知识库 · 引用来源</sub></td>
    <td width="33%"><img src="docs/assets/screens/agent-studio.jpg" alt="Agent Studio" /><br/><sub><b>Agent Studio</b> · 绑定 Skills 与知识库 · 测试对话</sub></td>
  </tr>
  <tr>
    <td width="33%"><img src="docs/assets/screens/notes.jpg" alt="笔记" /><br/><sub><b>笔记</b> · [[双链]] · 反向链接 · 未创建链接一键补全</sub></td>
    <td width="33%"><img src="docs/assets/screens/wiki.jpg" alt="Wiki" /><br/><sub><b>Wiki</b> · 页面树拖拽 · 引用笔记与产出</sub></td>
    <td width="33%"><img src="docs/assets/screens/growth.jpg" alt="成长画像" /><br/><sub><b>成长画像</b> · 活跃热力图 · 主题 · 质量 · AI 洞察</sub></td>
  </tr>
</table>

### 架构动画

> 以下动画为**示意动画**：由 [`docs/assets/gen_demo_gifs.py`](docs/assets/gen_demo_gifs.py) 按真实代码路径绘制（类名、阶段、判定分支均与源码一致），**不是运行录屏**，不代表任何性能数字。可执行 `python docs/assets/gen_demo_gifs.py` 重新生成。

<table>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/architecture.gif" alt="整体架构" width="100%" /><br/>
      <b>整体架构</b><br/>
      <sub>接入层 → Craft 编排 → 多 Agent → Claw 工具 → 记忆与基础设施</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/rag-pipeline.gif" alt="RAG 七步检索链" width="100%" /><br/>
      <b>RAG 七步检索链</b><br/>
      <sub>改写 → 向量 + BM25 → RRF 去重融合 → 重排 → 压缩 → 组装 → 溯源</sub>
    </td>
  </tr>
  <tr>
    <td width="50%" align="center">
      <img src="docs/assets/otac-loop.gif" alt="OTAC 循环" width="100%" /><br/>
      <b>OTAC 循环与重规划</b><br/>
      <sub>Observe → Think → Act → Check，Reviewer 判定 REPLAN / HUMAN / COMPLETE</sub>
    </td>
    <td width="50%" align="center">
      <img src="docs/assets/security-flow.gif" alt="安全链路" width="100%" /><br/>
      <b>安全链路</b><br/>
      <sub>HttpOnly Cookie JWT → 吊销校验 → RBAC → Harness → SSRF 出站校验</sub>
    </td>
  </tr>
</table>

---

## 项目状态（诚实声明）

本项目功能面很广，成熟度并不一致。下面按**真实代码状态**分级，并在 [依赖矩阵](#依赖矩阵) 里写清每个模块依赖什么、缺了会怎样。

| 等级 | 含义 | 模块 |
|---|---|---|
| ✅ **可用** | 主链路完整、有单元/集成测试覆盖，前端可操作 | 智能问答与 SSE、七步 RAG（向量 + BM25 + RRF + 重排 + 压缩 + 溯源）、知识库上传/版本/增量更新、Craft 三种模式与 OTAC 循环（**执行记录落库，可查历史**）、Swarm DAG 编排、JWT/RBAC、审计与脱敏、Prometheus 告警 |
| ✅ **可用 · Studio** | 本轮补齐服务层、接口、页面与测试，形成闭环（见下图） | **Skills 市场**（8 个内置 Skill、Fork、自建、运行时自动检索参考知识库）、**自定义 Agent**（系统提示 + 绑定 Skills + 知识库 + 测试对话）、**笔记**（Markdown、`[[双链]]`、反向链接、标签、AI 摘要、自动保存）、**Wiki**（知识空间、页面树、拖拽排序、引用笔记/产出）、**成长画像**（活跃热力图、主题、偏好格式、知识盲区、AI 洞察、写入语义记忆）、**输出中心** |
| 🟡 **需外部依赖** | 代码完整，需自行部署对应服务并打开开关 | 多模态（Ollama 视觉模型）、本地模型（vLLM / Ollama）、Graph RAG（Neo4j）、LDAP/AD 登录、Tavily 联网搜索、Nacos、OPA 合规、TTS |
| 🧪 **实验性** | 可运行但属于原型，不建议用于生产决策 | PPO 强化学习规划（表格型策略）、Agent 协商（ContractNet/Voting）、插件热加载（仅 SHA-256 白名单内 JAR）、Yjs 实时协作、文本/图片水印与 C2PA、计费与多租户（默认关闭） |
| ⛔ **未打通** | 有代码但端到端不可用，已在此明确标注 | SSO 的 OAuth2/OIDC 模式（LDAP 可用）、独立 `worker` 容器（镜像构建依赖未发布的 builder 镜像）、`model-training-service` 的 LoRA 训练链路（无消息消费者，仅脚手架） |

- 文中所有"预计提升 xx%""从 2s 降至 200ms"之类数字均为**设计目标**，本仓库没有附带可复现的基准测试。
- 微调模型（Planner / Reviewer / Safety LoRA）**不随仓库提供权重**。
- 当前测试结果与 CI 配置见 [测试](#测试)。

### 知识闭环

Studio 模块不是孤立的 CRUD 页面，而是一条首尾相接的链路：每一次提问、任务和 Skill 运行都能沉淀为笔记或产出，组织进 Wiki，再被成长画像统计，最终写回语义记忆、影响下一次回答。

```mermaid
flowchart LR
  subgraph 生产
    Q[智能问答] 
    C[任务指挥 Craft]
    S[Skills 运行]
    A[自定义 Agent 对话]
  end
  subgraph 沉淀
    N[笔记<br/>双链 · 反向链接]
    O[输出中心]
  end
  W[Wiki 知识空间<br/>页面树 · 引用]
  G[成长画像<br/>主题 · 格式 · 盲区]
  M[(语义记忆<br/>user_profile)]

  Q -- 存为笔记 --> N
  C -- 存为笔记 / 产出 --> N & O
  S -- 存为笔记 / 产出 --> N & O
  A -- 存为笔记 / 产出 --> N & O
  O -- 转为笔记 --> N
  N -- 引用 --> W
  O -- 引用 --> W
  Q -. 提问 / 反馈 .-> G
  C -. 任务 / 评分 .-> G
  N -. 沉淀量 .-> G
  G -- 同步到记忆 --> M
  M -- 召回偏好 --> C
  G -- 知识盲区 · 重新提问 --> Q
  S -- 绑定 --> A
```

| 环节 | 落地方式 |
|---|---|
| 生产 → 沉淀 | 问答气泡、Craft 交付结果、Skill / Agent 输出均有「存为笔记」「存到输出中心」，自动带上引用来源 |
| 沉淀 → 组织 | Wiki 页面可直接引用笔记或产出，内容随源头实时同步；源头删除后页面提示不可访问而不是报错 |
| 组织 → 洞察 | 成长画像统计提问、反馈、降级回答、任务评分与沉淀量，列出未答好的问题并可一键重新提问 |
| 洞察 → 记忆 | 「同步到记忆」把画像摘要写入 `SemanticMemoryService`（`user_profile` 类别，旧画像自动归档），Craft 召回记忆时据此调整回答 |
| 数据归属 | Studio 全部接口按当前用户隔离；访问他人数据与访问不存在的数据一律返回 404，防止 ID 枚举 |

### 依赖矩阵

**必需**：缺少时后端无法启动，或核心问答不可用。

| 依赖 | 用途 | 关键配置 | 缺失时的行为 |
|---|---|---|---|
| MySQL 8 | 业务数据、配置、审计、Studio 全部数据 | `MYSQL_HOST` `MYSQL_PORT` `MYSQL_DATABASE` `MYSQL_USERNAME` `MYSQL_PASSWORD` | **启动失败**（启动时加载 AI 配置与管理员账号） |
| JWT 密钥 | 登录令牌签名 | `JWT_SECRET`（≥ 32 字节、非占位符） | **启动失败**（`JwtUtils` 拒绝弱密钥） |
| 大模型 + Embedding | 生成、改写、向量化、摘要、洞察 | `BAILIAN_API_KEY`（默认 DashScope 兼容接口：`qwen-plus` / `text-embedding-v3` / `gte-rerank`） | 变量未定义则**启动失败**；密钥无效时可启动，问答返回降级提示，Studio 的 AI 能力（运行 Skill、Agent 对话、摘要、洞察）返回 503 |
| Redis 7 | 令牌吊销、RAG 缓存、限流、MQ 兜底队列 | `REDIS_HOST` `REDIS_PORT` `REDIS_PASSWORD` | 可启动；**本轮已修复**：RAG 缓存读写失败时跳过缓存，问答照常进行；令牌吊销校验在 Redis 不可用时放行（fail-open） |
| Milvus 2.3（+ etcd + MinIO） | 向量检索 | `MILVUS_HOST` `MILVUS_PORT` `MILVUS_COLLECTION` | 可启动；检索为空时回答走降级路径；新文档解析失败 |

**可选**：默认关闭或缺失时自动降级，不影响上面的主链路。

| 依赖 | 用途 | 开关 / 配置 | 缺失或关闭时的行为 |
|---|---|---|---|
| MinIO（Milvus 之外） | 知识库原文件、技术博客站点包、TTS 音频 | `MINIO_ENDPOINT` `MINIO_ACCESS_KEY` `MINIO_SECRET_KEY` | 知识库文件回退到本地 `uploads/knowledge/`；TTS 缓存不可用 |
| RabbitMQ | 文档解析、博客抓取等异步任务 | `RABBITMQ_HOST` `RABBITMQ_PORT` `RABBITMQ_USERNAME` `RABBITMQ_PASSWORD` | 发送失败写入 Redis 延迟队列；**本轮新增** `RedisDelayQueueRelay` 每 30 秒补投，Broker 恢复后任务自动继续 |
| Python AI 服务（gRPC） | 本地 Embedding / 重排 / 安全检测 | `grpc.ai-service.enabled`（默认 `false`） | 使用 Spring AI Embedding、DashScope 重排或本地重排、本地安全规则 |
| Ollama 视觉模型 | 多模态图片描述与 OCR | `multimodal.*`（默认 `http://localhost:11434`，`llava`） | 图片检索返回空并回退到文本 RAG；OCR 返回失败结果 |
| vLLM / Ollama 本地模型 | 规划 / 审查走本地模型 | `local-model.enabled`（默认 `false`） | 使用云端默认模型 |
| Neo4j | Graph RAG 实体关系检索 | `GRAPHRAG_ENABLED`（默认 `false`）`NEO4J_URI` | 退回向量 + BM25；图谱路径与构建接口在 Neo4j 不可用时报错 |
| Tavily | 联网搜索工具 | `WEB_SEARCH_ENABLED`（默认 `false`）`TAVILY_API_KEY` | 工具返回空结果；**本轮已修复**：未设置 `TAVILY_API_KEY` 时不再导致本地启动失败 |
| LDAP / AD | 企业目录登录 | `SSO_ENABLED` `SSO_PROVIDER_TYPE=LDAP` | 使用本地账号；OAuth2/OIDC 模式未打通 |
| Nacos | 配置中心 | `NACOS_ENABLED`（默认 `false`） | 使用数据库配置；compose 中的 Nacos 需先在 MySQL 手动创建 `nacos` 库 |
| OPA | 合规策略评估 | `OPA_ENABLED` `COMPLIANCE_ENABLED`（默认 `false`） | 关闭时一律放行；开启后 OPA 不可达则拒绝（fail-closed） |
| Prometheus / Grafana / Loki / Alertmanager / Jaeger | 指标、日志、告警、链路 | `METRICS_TOKEN` `ALERT_WEBHOOK_TOKEN` `GRAFANA_ADMIN_PASSWORD` `LOKI_URL` `JAEGER_ENDPOINT` | 应用正常运行，仅缺少观测数据 |
| TTS（Edge-TTS / CosyVoice / DashScope） | 语音播报 | `TTS_ENABLED`（默认 `false`） | 前端隐藏播放入口，接口提示未启用 |

**实验性开关**：全部默认关闭。

| 功能 | 开关 | 说明 |
|---|---|---|
| PPO 强化学习规划 | `AGENTCRAFT_RL_ENABLED` | 关闭时相关 Bean 不加载，Craft 正常规划 |
| Agent 协商 | 数据库配置 `negotiation.enabled` | 关闭或异常时退回默认分配 |
| 插件热加载 | `PLUGIN_ENABLED` + `PLUGIN_ALLOWED_SHA256` | 白名单为空时拒绝一切上传 |
| Yjs 实时协作 | `COLLABORATION_ENABLED` | 默认 Nginx 未代理 `/ws/collab`，需自行配置 |
| 计费 / 多租户 / API Key | `BILLING_ENABLED` `TENANT_ENABLED` `API_KEY_ENABLED` | **本轮已修复**：此前 `application.yml` 写死 `false`，环境变量无效 |
| 水印 / C2PA | `WATERMARK_ENABLED` | 文本水印本地可用；图片盲水印与 C2PA 依赖的 Python 端点尚未实现 |

**最小启动**（Docker Compose）：在项目根目录创建 `.env`，至少填写 `BAILIAN_API_KEY`、`JWT_SECRET`、`GRAFANA_ADMIN_PASSWORD`、`ALERT_WEBHOOK_TOKEN`、`METRICS_TOKEN`，其余变量在 `docker-compose.yml` 中均有默认值。只想看界面可以用 [演示模式](#演示模式无需后端)，不需要任何依赖。

<details>
<summary>已知配置差异（尚未修复，部署时请留意）</summary>

- `tts.*`、`collaboration.*`、`watermark.*` 的部分子配置写在 `agentcraft.` 前缀下，与对应 `@ConfigurationProperties` 前缀不一致：总开关可以通过环境变量生效，但 `COSYVOICE_API_KEY`、`DASHSCOPE_TTS_API_KEY`、水印服务地址等子项目前不会绑定。
- `LOCAL_MODEL_BASE_URL`、`TEI_BASE_URL`、`MODEL_TRAINER_URL`、`VLLM_*_URL`、`AI_SERVICE_GRPC_*`、`CAFFEINE_*` 在 `.env.example` 中列为预留，后端尚未读取。
- `NEGOTIATION_ENABLED` 环境变量无效，协商开关读取数据库配置 `negotiation.enabled`。
- compose 中的 `worker` 服务依赖未发布的 `agentcraft-backend:builder` 镜像，且 `WorkerApplication` 的 `@MapperScan` 未覆盖其组件依赖的 Mapper，默认部署请忽略该服务。
- `.env.example` 中 `SSO_PROVIDER_TYPE=oauth2`：若同时设置 `SSO_ENABLED=true` 会因缺少 `LdapTemplate` 启动失败，启用 SSO 时请改为 `LDAP`。
- `.env.example` 中 `MINIO_ROOT_USER=agentcraft` 与 compose / 后端默认的 `minioadmin` 不一致，修改时两边需同步；`MULTIMODAL_OCR_ENGINE`、`MULTIMODAL_EMBEDDING_URL` 与 `multimodal.*` 实际键名不一致，不会生效。

本轮已修复的配置问题：`TAVILY_API_KEY` 缺省导致本地启动失败、计费/多租户/API Key 开关写死、`HIERARCHICAL_MODEL_ENABLED` 绑定到错误的键、`HIKARI_*` 未生效、`.env.example` 中 `LOKI_URL` 路径重复。

</details>

---

## 亮点速览

| 能力 | 说明 |
|---|---|
| **七步 RAG 检索链** | Vector + BM25 + RRF + Rerank + Compression + 句子级溯源，支持多模态输入 |
| **目标驱动的 Craft Engine** | SIMPLE / COMPLEX / COLLABORATIVE 三种模式，OTAC 循环 + 多 Agent DAG 协作 |
| **多 Agent 协作编排** | Planner / Researcher / Analyst / Writer / Coder / Reviewer 等角色，DAG 拓扑并行执行 |
| **知识闭环 Studio** | Skills 市场、自定义 Agent、笔记双链、Wiki 知识空间、成长画像：产出 → 沉淀 → 组织 → 洞察 → 记忆 |
| **企业级安全** | RBAC 资源级权限、LDAP/AD 登录（OAuth2/OIDC 未打通）、HarnessEngine 输入输出约束治理 |
| **私有化模型一体机** | vLLM / Ollama / TGI 本地部署，TEI 私有化 Embedding，OpenAI-compatible 统一接入 |
| **Tech Blog Hub** | 一句话抓取 Anthropic / OpenAI / Google DeepMind / Meta AI 博客，自动生成离线知识库站点 |
| **A/B 实验 + 自适应规划** | 稳定哈希分流、variant 级独立 ChatModel，Planner 基于历史成功率自我进化 |
| **开放协议与 MCP 生态** | OpenClaw 兼容 MCP，对外暴露工具能力，支持与 CrewAI / AutoGen / Dify 互调 |
| **可观测性栈** | Prometheus + Grafana + Loki + Alertmanager 一键部署，内置预置大盘与告警规则 |

---

## 核心能力

### 智能问答（Chat）

- 七步检索链（改写 → 向量 → BM25 → RRF → 重排 → 压缩 → 组装）生成精准答案
- 答案句子级溯源（`ProvenanceService`），逐句标注来源文档、页码、章节与相关性分数
- SSE 流式输出，支持 `intent` / `rewrite` / `retrieval` / `token` / `reflection` / `done` 等事件
- 新版 `CraftEngine` 完全异步 `.subscribe()`，不阻塞 Tomcat 线程

### 任务工坊（Craft）

- **SIMPLE**：短问题直接 ReAct → 知识库检索 → 即时回答
- **COMPLEX**：AutoPlanner → Swarm 多 Agent 协作 → LoopEngine 迭代 → 结果综合
- **COLLABORATIVE**：检查点暂停 → 人类确认 → 继续执行

### 多 Agent 协作与记忆

- `SwarmOrchestrator` 驱动多角色 DAG 拓扑并行（Kahn 算法分层 + `CompletableFuture`）
- `Reviewer` 从事实性 / 完整性 / 安全性 / 格式四维度评分
- 四级长期记忆：Working（Redis）/ Semantic / Episodic / Procedural（MySQL）

### 知识库管理

- 支持 PDF / DOCX / MD / TXT 多格式上传，异步解析、智能分片、向量化索引
- `KbDocumentVersion` + 内容哈希实现增量更新（diff 增删改），避免全量重建
- 前端版本管理页面支持发布、回滚、LCS 行级 Diff 高亮

### Studio 知识工作台

- **Skills 市场**：8 个内置 Skill（论文精读、代码审查、会议纪要、合同风险审阅等），可 Fork 或自建；运行时合并参考知识库检索并标注引用
- **自定义 Agent**：系统提示、输出风格、温度、绑定 Skills 与知识库，内置测试对话
- **笔记**：Markdown、`[[双链]]` 与反向链接、标签、AI 摘要、自动保存；问答、任务、Skill、Agent 的结果都能一键存为笔记
- **Wiki**：知识空间 + 页面树，页面可引用笔记与产出，拖拽调整层级与顺序
- **成长画像**：活跃度、关注主题、偏好格式、回答质量与知识盲区，AI 洞察可写入语义记忆反哺 Craft

### 多模态与联网

- 图片 / PDF 截图作为问题输入，OCR（Tesseract / Ollama）+ 多模态 Embedding + 视觉检索融合
- Tavily 实时网页搜索，知识库与互联网双源交叉验证
- WebBridge 浏览器自动化（Playwright + Chromium），MCP 工具形式暴露给 Agent

### 平台与企业能力

- **A/B 实验平台**：稳定哈希分流、variant 级独立 ChatModel、实验指标统计
- **RAG 评测平台**：Recall@K / MRR / Context Precision / Answer Relevance / Faithfulness
- **统一审计中心**：多维度查询 `qa_message`，自动脱敏导出
- **Trace 可视化**：消息级与 Craft 级执行轨迹、MCP 调用、Reflection、Provenance
- **AI 配置中心**：数据库驱动参数热更新，无需重启
- **数据大屏**：真实业务数据聚合 + Micrometer 可观测指标

---

## 架构设计

```
+------------------------------------------------------------------+
|                        接入层 (Access Layer)                      |
|  REST API  |  SSE Stream  |  WebSocket Speech  |  MCP/OpenClaw  |
|  Multimodal Input  |  Agent Interop Gateway (CrewAI/AutoGen/Dify) |
+------------------------------------------------------------------+
|                        编排层 (Orchestration)                     |
|  CraftEngine  |  SelfEvolvingPlanner  |  SwarmOrchestrator      |
|  LoopEngine   |  HarnessEngine        |  OpenClawGateway        |
+------------------------------------------------------------------+
|                        智能体层 (Agent Layer)                     |
|  Planner | Researcher | Analyst | Writer | Coder | Reviewer | Browser |
+------------------------------------------------------------------+
|                        工具层 (Claw Tools)                        |
|  KnowledgeClaw  |  ResearchClaw  |  CodeClaw  |  BrowserClaw      |
|  MultimodalClaw |  TechBlogHub（抓取 → 翻译 → 摘要 → 标签 → 索引 → 导出）|
+------------------------------------------------------------------+
|                        记忆层 (Memory)                            |
|  Working(Redis) | Semantic(MySQL) | Episodic(MySQL) | Procedural(MySQL) |
+------------------------------------------------------------------+
|                        基础设施 (Infrastructure)                  |
|  Spring Boot | Spring AI | MyBatis Plus | MySQL | Redis | Milvus | MinIO |
|  Prometheus | Grafana | Loki | Alertmanager | RabbitMQ | Nacos | Neo4j |
|  vLLM / Ollama / TGI / TEI (Local LLM)                            |
+------------------------------------------------------------------+
```

### 三种执行模式

| 模式 | 触发条件 | 执行流程 | 适用场景 |
|------|---------|---------|---------|
| **SIMPLE** | 短问题、疑问词开头 | ReAct Agent → 知识库检索 → 即时回答 | "什么是 RAG？" |
| **COMPLEX** | 分析/生成/报告等复杂动词 | AutoPlanner → Swarm 编排 → LoopEngine 迭代 → 综合 | "生成一份 AI 行业研究报告" |
| **COLLABORATIVE** | "帮我确认""先给我看看" | 计划 → 检查点暂停 → 人类确认 → 继续 | "帮我确认这个方案是否可行" |

### LoopEngine 与 HarnessEngine

**LoopEngine** 持续监控复杂任务执行：

- `OtacLoop`：Observe-Think-Act-Check 四步循环
- `ReviewerLoop`：四维度评分，未通过生成改进建议
- `BudgetLoop`：按 Token / 步骤 / 耗时三维跟踪预算
- `ReflectionLoop`：自纠错，最多 2 轮

Loop 优先级：`OtacLoop` > `ReviewerLoop` > `ReflectionLoop` > `BudgetLoop`。

**HarnessEngine** 在关键节点进行约束治理：

| 阶段 | 检查内容 |
|------|---------|
| `PRE_INPUT` | 敏感词、Prompt 注入、权限、输入长度与格式 |
| `PRE_EXECUTION` | 计划 / URL 预检查、预算与配额预校验 |
| `PER_STEP` | 步骤级预算、输出、URL 白名单 |
| `POST_OUTPUT` | 事实一致性、安全兜底、输出格式、禁忌词过滤 |

决策结果：`BLOCK` / `HUMAN` / `DEGRADE` / `WARN` / `ALLOW`。

### LLM 调用韧性治理

`ResilientChatModel` 基于 Resilience4j 对 `ChatModel` 统一包装：

- 熔断（CircuitBreaker）/ 限流（RateLimiter）/ 隔离（Bulkhead）/ 超时（TimeLimiter）/ 降级（Fallback）
- 覆盖同步 `call()` 与流式 `stream()` 两条路径
- 阈值通过 `llm.resilience.*` 外置到 `application.yml`


---

## 技术栈

### 后端

| 层 | 技术 | 说明 |
|----|------|------|
| 框架 | Spring Boot 3.4.13 + Spring AI 1.1.4 | AI 原生开发框架 |
| 安全 | Spring Security + JWT + RBAC + SSO | 无状态认证，LDAP/AD/OAuth2/OIDC |
| ORM | MyBatis Plus 3.5.7 | 高效 CRUD + 条件构造器 |
| 向量数据库 | Milvus 2.3.4 | 1024 维，双 Collection（文本 + 图片） |
| 缓存 | Redis 7 + Caffeine | L1/L2 多级缓存 |
| 对象存储 | MinIO 8.5.7 | 文档与离线站点存储 |
| 关键词搜索 | Lucene 8.11 + smartcn | 中文 BM25 检索 |
| 文档解析 | PDFBox 3.0 + POI 5.2 | PDF/DOCX 提取 |
| OCR | Tesseract / Ollama | 图片 / PDF 截图文字提取 |
| 本地模型 | vLLM / Ollama / TGI | OpenAI-compatible API |
| 本地 Embedding | TEI | HuggingFace 私有化 Embedding |
| 韧性治理 | Resilience4j 2.1.0 | 熔断、限流、隔离、超时、降级 |
| 语音识别 | DashScope Paraformer | 实时流式 ASR |
| 联网搜索 | Tavily API | 实时网页检索 |
| 消息队列 | RabbitMQ | 异步任务、削峰填谷 |
| 配置中心 | Nacos | 统一配置 + 热更新 |
| 链路追踪 | OpenTelemetry + Jaeger | 分布式全链路追踪 |
| 图数据库 | Neo4j | Graph RAG 知识图谱 |
| 可观测性 | Micrometer + Loki Logback Appender | 指标与日志 |

### 前端

| 层 | 技术 | 说明 |
|----|------|------|
| 框架 | Vue 3.5.29 + Vite 7.3 | 组合式 API |
| UI 库 | Element Plus 2.13.5 | 按需自动导入 |
| 状态管理 | Pinia 3.0.4 | 类型安全 Store |
| 路由 | Vue Router 5.0.3 | 动态路由 + 管理员守卫 |
| 设计系统 | Forgent Design（iOS × Codex） | 系统字体、材质层级、hairline 边框、Spring 动效、明暗双主题 |
| 图表 | ECharts 6.0 | 数据可视化 |
| Markdown | marked 17.0 + highlight.js + DOMPurify | 富文本渲染 + XSS 过滤 |
| PWA | Vite PWA Plugin + Workbox | 离线访问、自动更新 |

### 基础设施（Docker Compose）

| 服务 | 容器端口 | 宿主机端口 | 说明 |
|------|---------|----------|------|
| **核心数据与缓存** |
| MySQL | 3306 | 3307 | 业务数据库 |
| Redis | 6379 | 6380 | 缓存 + 会话 |
| Milvus | 19530 | 19530 | 向量数据库 |
| etcd | 2379 | - | Milvus 元数据依赖 |
| MinIO API | 9000 | 9002 | 对象存储 API |
| MinIO 控制台 | 9001 | 9003 | 对象存储控制台 |
| Neo4j | 7687 | 7687 | Graph RAG 图数据库 |
| **应用服务** |
| 后端 | 8080 | 8080 | REST + SSE API |
| 前端 | 80 | 80 | 主入口 |
| python-ai-service | 50051 | - | Python AI 子服务（gRPC） |
| worker | - | - | 异步任务 Worker |
| model-training-service | 8082 | 8082 | 模型微调训练服务 |
| vllm-planner | 8000 | 8000 | vLLM Planner（可选 Phase 3） |
| vllm-reviewer | 8001 | 8001 | vLLM Reviewer（可选 Phase 3） |
| **消息与配置** |
| RabbitMQ | 5672 | 5672 | 消息队列 |
| RabbitMQ 管理台 | 15672 | 15672 | 消息队列控制台 |
| Nacos | 8848 | 8848 | 配置中心 |
| **可观测性** |
| Prometheus | 9090 | 9090 | 指标抓取 |
| Grafana | 3000 | 3000 | 可观测性大盘 |
| Loki | 3100 | 3100 | 日志接收端 |
| Alertmanager | 9093 | 9093 | 告警通知管理 |
| Jaeger | 4317 | 4317 | 分布式链路追踪 |
| **治理** |
| OPA | 8181 | 8181 | 合规策略引擎 |

---

## 项目结构

```
AgentCraft-Claw/
├── backend/                    # 后端 (Spring Boot)
│   ├── src/main/java/com/simon/agentcraft/
│   │   ├── abtest/             # A/B 实验平台
│   │   ├── agent/              # ReAct Agent 核心
│   │   ├── claw/               # Claw 工具抽象与注册中心
│   │   ├── common/             # 结果封装、异常、常量、JWT
│   │   ├── config/             # 配置中心
│   │   ├── controller/         # REST + SSE + MCP 控制器
│   │   ├── craft/              # Craft Engine + AutoPlanner + SelfEvolvingPlanner
│   │   ├── entity/             # 实体 + DTO + VO
│   │   ├── harness/            # HarnessEngine 约束治理
│   │   ├── llm/                # LLM 接入与韧性治理
│   │   ├── loop/               # LoopEngine 执行循环
│   │   ├── mapper/             # MyBatis Plus Mapper
│   │   ├── mcp/                # MCP 工具（@Tool 注解暴露）
│   │   ├── memory/             # 四级记忆
│   │   ├── metrics/            # Micrometer 指标封装
│   │   ├── multimodal/         # 多模态 RAG
│   │   ├── openclaw/           # OpenClaw 协议 + Agent 协作
│   │   ├── reflection/         # 人机协作检查点
│   │   ├── safety/             # 多维安检
│   │   ├── security/           # JWT + Spring Security + RBAC + SSO
│   │   ├── service/            # 业务服务层
│   │   ├── swarm/              # SwarmOrchestrator
│   │   └── techblog/           # TechBlogHub
│   ├── src/main/resources/     # application.yml / prompts / logback
│   └── src/test/               # 单元测试 + 集成测试 + H2 schema
├── frontend/                   # 前端 (Vue 3 + Vite)
│   ├── src/api/                # Axios API 封装
│   ├── src/components/         # 品牌 Logo、应用外壳（⌘K 面板 / 页头）、业务组件
│   ├── src/demo/               # 演示模式：模拟数据 + SSE 回放（仅 demo 构建包含）
│   ├── src/styles/forgent.css  # 设计系统：token、Element Plus 主题、排版
│   ├── src/router/             # 路由配置
│   ├── src/stores/             # Pinia 状态
│   ├── src/views/              # 页面视图
│   └── vite.config.ts          # 开发代理、代码分割
├── desktop/                    # 桌面应用 (Electron + Vue 3)
│   ├── src/main/               # Electron 主进程（Docker 编排、IPC）
│   ├── src/preload/            # 预加载脚本（contextBridge）
│   ├── src/renderer/           # Vue 3 看板界面
│   ├── build/                  # 图标资源
│   └── README.md               # 桌面应用说明
├── docs/                       # 数据库脚本与运维 Runbook
│   ├── agentcraft.sql
│   └── operations-runbook.md
├── infra/                      # 可观测性与告警配置
│   ├── prometheus/
│   ├── grafana/
│   ├── alertmanager/
│   └── opa/
├── python-ai-service/          # Python AI 子服务（Embedding/Rerank/OCR/安全审查）
├── model-training-service/     # 模型微调训练服务
├── sdk/                        # Java / JavaScript / Python SDK
├── docker-compose.yml          # 全栈一键部署
├── .env.example                # 环境变量模板
├── 环境/                        # 本地开发工具（Maven 等，未纳入 Git）
└── README.md                   # 本文档
```

> **关于 `环境/` 目录**：该目录用于存放本地开发所需的 Apache Maven 等工具二进制，因体积较大且可从官网下载，**未纳入 Git 版本控制**。Docker 部署无需此目录；本地开发请自行安装 Java 17+ / Maven 3.9+ / Node 20+，或从官网下载后放置于此。

---

## 快速开始

### 环境要求

| 场景 | 必备依赖 | 说明 |
|---|---|---|
| **Docker 一键部署** | Docker 24+、Docker Compose 2.20+ | 推荐，所有运行时依赖自动拉起 |
| **本地开发后端** | Java 17+、Maven 3.9+ | 项目根目录 `环境/` 为本地工具目录，**未纳入 Git**，需自行安装或下载 |
| **本地开发前端** | Node.js 20+、npm 10+ | 使用项目自带的 `package.json` |
| **本地开发数据库** | MySQL 8.0、Redis 7、Milvus 2.3+ | 可通过 `backend/docker-compose.dev.yml` 一键启动 |
| **桌面应用** | Docker Desktop、Node 20+ | 通过 `desktop/` 下的 Electron 控制台一键启动全栈 |

> 数据库、缓存、向量检索等依赖均可通过 Docker Compose 自动启动，无需单独安装。
>
> ⚠️ **注意**：仓库中的 `环境/` 目录包含 Apache Maven 等本地开发工具二进制，体积较大，未提交到 Git。若你在 Windows 本地使用项目自带的 Maven，请将对应版本解压到 `环境/apache-maven-x.x.x/` 并在 IDE / 终端中配置 `MAVEN_HOME`。

### 资源要求参考

`docker-compose.yml` 已声明各服务的 CPU / 内存资源限制，供 Docker 调度参考。实际占用取决于负载与启用的功能模块。

| 部署模式 | 建议内存 | 建议 CPU | 说明 |
|---|---|---|---|
| **全量启动**（含 vLLM / Model Training / Python AI 服务） | 64 GB+ | 16 核+ | 含 GPU 时 vLLM 性能最佳，CPU 模式仅用于体验 |
| **标准开发**（注释掉 vLLM 与 Model Training） | 16 GB+ | 8 核+ | 包含后端、前端、数据库、缓存、向量库、可观测性 |
| **最小体验**（仅 backend + frontend + 基础依赖） | 8 GB+ | 4 核+ | 使用 `backend/docker-compose.dev.yml` + 手动启动前后端 |

> 💡 **提示**：首次 `docker compose up` 会拉取多个镜像并构建前后端，建议预留足够磁盘空间（≥ 20 GB）与稳定网络。若本地资源不足，可注释掉 `docker-compose.yml` 中 Phase 3（vLLM / Model Training）相关服务。

### 演示模式（无需后端）

只想看界面和交互？不需要 Docker、数据库或模型，几十秒即可在本地跑起完整前端：

```bash
cd frontend
npm install
npm run dev:demo        # http://localhost:5173 ，登录页已预填演示账号
# 或构建静态演示站点：npm run build:demo  → 产物在 frontend/dist-demo/
```

演示模式由 `VITE_DEMO=true`（见 `frontend/.env.demo`）开启：在 axios 适配器、`fetch` 与 `EventSource` 三处拦截请求，用 `frontend/src/demo/` 中的模拟数据驱动真实页面；问答与 Craft 的 SSE 事件名和载荷与后端契约逐字段一致。生产构建（`npm run build`）中这部分代码会被完全摇树移除。

### 方式一：Docker 一键部署（推荐）

```bash
# 1. 克隆项目并进入目录
cd AgentCraft-Claw

# 2. 复制环境变量模板并填写真实值
cp .env.example .env
# 必填：BAILIAN_API_KEY、JWT_SECRET（≥ 32 字节）、GRAFANA_ADMIN_PASSWORD
# 强烈建议：AGENTCRAFT_ADMIN_PASSWORD（≥ 12 位）、ALERT_WEBHOOK_TOKEN、METRICS_TOKEN、
#           OPENCLAW_HMAC_SECRET、MYSQL_ROOT_PASSWORD、MINIO_ROOT_PASSWORD
# 生成随机值：openssl rand -base64 32

# 3. 一键启动（首次构建需要 3-5 分钟）
docker compose up -d --build

# 4. 查看后端日志等待启动完成
docker compose logs -f backend
```

**访问地址**：

| 服务 | 地址 | 说明 |
|------|------|------|
| 前端 | http://localhost | 主入口 |
| 后端 API | http://localhost/api | REST API |
| 健康检查 | http://localhost/api/actuator/health | 无需认证 |
| Prometheus | http://localhost:9090 | 指标抓取 |
| Grafana | http://localhost:3000 | 账号来自 `.env` 的 `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD`（未设置密码时 compose 拒绝启动） |
| Alertmanager | http://localhost:9093 | 告警路由与静默 |

**首次部署注意事项**：

1. MySQL 会自动执行 `docs/agentcraft.sql` 初始化数据库（脚本中**不含任何默认账号密码**）。
2. 必须设置 `BAILIAN_API_KEY` 与 `JWT_SECRET`（长度 ≥ 32 字节），否则后端启动失败。
3. **管理员账号由 `AdminBootstrapRunner` 在首次启动时创建**：
   - 用户名取 `AGENTCRAFT_ADMIN_USERNAME`（默认 `admin`），密码取 `AGENTCRAFT_ADMIN_PASSWORD`（必须 ≥ 12 位）；
   - 未设置密码时生成 20 位随机密码，**只在本次启动日志中打印一次**：`docker compose logs backend | grep -i "admin"`；
   - 数据库中已存在任意管理员时不做任何事。
4. 端口已映射到 3307/6380/9002/9003 等避免本地冲突。
5. Nacos、插件上传、SSO、Graph RAG 默认关闭，按需通过 `NACOS_ENABLED`、`PLUGIN_ENABLED`、`SSO_ENABLED`、`GRAPHRAG_ENABLED` 打开。

> 📖 **新用户必读**：部署完成后，用上面创建的管理员账号登录，并按 [docs/getting-started.md](docs/getting-started.md) 完成 AI Key 配置与知识库上传，即可开始 RAG 对话。

> **关于 `环境/` 目录**：Docker 部署无需关心此目录，所有构建在容器内完成。`环境/` 仅用于存放本地开发工具（如 Apache Maven），因体积较大未纳入 Git；如需本地开发，请自行安装 Java 17+ / Maven 3.9+ / Node 20+，或从官网下载对应版本放置其中。

```bash
# 常用命令
docker compose down -v                    # 停止并清理数据
docker compose -f backend/docker-compose.dev.yml up -d  # 仅启动基础设施
docker compose up -d --build frontend     # 重建前端
docker compose up -d --build backend      # 重建后端
docker compose ps                         # 查看服务状态
```

### 方式二：本地开发

#### 1. 启动基础设施

```bash
cd backend
docker compose -f docker-compose.dev.yml up -d
```

该命令会启动 MySQL（映射到宿主机 `3307`）、Redis（`6380`）、Milvus、MinIO 等开发依赖。

#### 2. 初始化数据库

```bash
# 使用命令行客户端（确保 MySQL 客户端在 PATH 中）
mysql -u root -p -h localhost -P 3307 < docs/agentcraft.sql
```

> 若本地没有 MySQL 客户端，也可通过 Docker 执行：
> `docker exec -i agentcraft-mysql mysql -u root -p${MYSQL_ROOT_PASSWORD} agentcraft < docs/agentcraft.sql`

#### 3. 配置环境变量

**Linux / macOS：**

```bash
export BAILIAN_API_KEY=sk-your-api-key
export JWT_SECRET=$(openssl rand -base64 32)
export MYSQL_ROOT_PASSWORD=root
export AGENTCRAFT_ADMIN_PASSWORD='change-me-to-a-long-password'
export COOKIE_SECURE=false   # 本地 http 开发需关闭，生产 https 保持 true
```

**Windows（CMD）：**

```cmd
set BAILIAN_API_KEY=sk-your-api-key
set JWT_SECRET=your-random-string-at-least-32-characters
set MYSQL_ROOT_PASSWORD=root
set AGENTCRAFT_ADMIN_PASSWORD=change-me-to-a-long-password
set COOKIE_SECURE=false
```

**Windows（PowerShell）：**

```powershell
$env:BAILIAN_API_KEY="sk-your-api-key"
$env:JWT_SECRET="your-random-string-at-least-32-characters"
$env:MYSQL_ROOT_PASSWORD="root"
$env:AGENTCRAFT_ADMIN_PASSWORD="change-me-to-a-long-password"
$env:COOKIE_SECURE="false"
```

#### 4. 启动后端

```bash
cd backend

# 若系统已全局安装 Maven
mvn clean spring-boot:run

# 若使用项目本地 Maven 环境（Windows 示例）
# C:\path\to\AgentCraft-Claw\环境\apache-maven-3.9.6\bin\mvn.cmd clean spring-boot:run
```

#### 5. 启动前端

```bash
cd frontend
npm install
npm run dev
# 默认访问 http://localhost:5173
```

> **Windows 用户提示**：项目 `环境/` 目录中的 Maven 未上传。若不想修改系统环境变量，可直接使用绝对路径调用 `环境/apache-maven-3.9.6/bin/mvn.cmd`，或在 IDE 中配置 Maven 路径为 `$(PROJECT_ROOT)/环境/apache-maven-3.9.6`。

---

## 新用户配置指南

部署或安装完成后，打开浏览器访问 `http://localhost`，使用首次启动时创建的管理员账号登录（见上文「首次部署注意事项」第 3 条）。随后请参考 [docs/getting-started.md](docs/getting-started.md) 完成进入系统后的**首次软件配置**：

1. **配置 AI Provider**：在「AI Config → 基础连接」中确认/填写 `BAILIAN_API_KEY`。
2. **上传知识库**：在「Knowledge」中上传至少一个 PDF / DOCX / TXT / MD 文档，等待状态变为 `ready`。
3. **开始 RAG 对话**：返回「Chat」，选择知识库后提问，体验带来源引用的智能问答。

> ⚠️ 若使用了日志中打印的随机密码，请登录后立即在「个人中心」修改；修改密码会使该用户此前签发的所有令牌失效。

该指南同时覆盖 Docker 部署与桌面应用两种入口，并提供常见问题的排查方法。

---

## 桌面应用

针对 Windows 用户，项目提供基于 Electron 的桌面控制台，无需命令行即可一键本地启动、停止和监控 Forgent。

### 环境要求

- Windows 10/11 x64
- Docker Desktop 已安装并运行
- Node.js 20+

### 安装与启动

```bash
cd desktop
npm install
npm run dev
```

首次启动会弹出环境变量配置向导，填写 `BAILIAN_API_KEY`、`JWT_SECRET`、`MYSQL_ROOT_PASSWORD` 后即可一键启动全栈。点击「打开前端」按钮将调用系统浏览器访问主界面。

### 构建安装包

```bash
cd desktop
npm run dist
```

构建产物位于 `desktop/dist/`，包含 Windows NSIS 安装程序。安装包会打包 `docker-compose.yml`、前后端构建上下文及初始化脚本，Docker 镜像在首次启动时在线拉取。

### 桌面应用功能

| 功能 | 说明 |
|---|---|
| Docker 环境检测 | 启动前检测 Docker Desktop，缺失时引导下载 |
| 一键启动/停止 | 调用 `docker compose up -d --build` / `down` |
| 服务状态看板 | 实时显示 mysql、redis、milvus、backend、frontend 等容器状态 |
| 实时日志 | 通过 IPC 推送 Docker Compose 输出 |
| 环境变量向导 | 可视化编辑 `.env`，自动校验必填项并支持生成 JWT Secret |
| 打开前端 | 调用系统浏览器访问 `http://localhost` |

更多细节请参考 [desktop/README.md](desktop/README.md)。

> 📖 **新用户必读**：安装完成后，请按 [docs/getting-started.md](docs/getting-started.md) 中的「路径 B：桌面应用安装后的配置」进入系统，随后完成 AI Key 配置与知识库上传，开始 RAG 对话。

---

## 部署后验证

```bash
# 1. 服务状态
docker compose ps
# 期望：所有服务均为 healthy

# 2. 后端健康检查
curl http://localhost/api/actuator/health

# 3. Prometheus Targets
# 访问 http://localhost:9090/targets，确认 agentcraft-backend 为 UP

# 4. Grafana 数据源
# 访问 http://localhost:3000，确认 Prometheus 与 Loki 测试通过

# 5. Alertmanager 状态
curl http://localhost:9093/api/v2/status

# 6. 模拟告警推送
curl -X POST http://localhost/api/internal/alerts/webhook \
  -H "Content-Type: application/json" \
  -d '{
    "version": "4",
    "status": "firing",
    "alerts": [{
      "status": "firing",
      "labels": {"alertname": "AgentCraftTestAlert", "severity": "warning"},
      "annotations": {"summary": "测试告警", "description": "用于验证告警通道"},
      "startsAt": "2024-01-01T00:00:00Z"
    }]
  }'
```

> 完整运维 Runbook 见 `docs/operations-runbook.md`。


---

## 配置说明

<details>
<summary>点击展开：环境变量</summary>

复制 `.env.example` 为 `.env` 并按需填写。生产环境必须修改所有默认密码。

| 变量 | 必填 | 说明 |
|------|------|------|
| `BAILIAN_API_KEY` | 是 | 阿里云百炼 API Key，用于 LLM / Embedding / Rerank |
| `JWT_SECRET` | 是 | JWT 签名密钥，长度 ≥ 32 字节 |
| `GRAFANA_ADMIN_PASSWORD` | 是 | Grafana 管理员密码，未设置时 compose 拒绝启动 |
| `AGENTCRAFT_ADMIN_USERNAME` / `AGENTCRAFT_ADMIN_PASSWORD` | 强烈建议 | 首次启动创建的管理员；密码 ≥ 12 位，留空则生成随机密码并只打印一次 |
| `ALERT_WEBHOOK_TOKEN` | 强烈建议 | Alertmanager → 后端 webhook 的 Bearer 令牌；未配置时 webhook 一律拒绝 |
| `METRICS_TOKEN` | 强烈建议 | Prometheus 抓取 `/actuator/prometheus` 的 Bearer 令牌 |
| `OPENCLAW_HMAC_SECRET` | 强烈建议 | 外部 Agent 回调签名密钥（`X-Timestamp` + `X-Signature`） |
| `COOKIE_SECURE` | 否 | 登录 Cookie 是否带 `Secure`，默认 `true`；本地 http 调试设为 `false` |
| `PLUGIN_ENABLED` / `PLUGIN_ALLOWED_SHA256` | 否 | 插件上传开关与 JAR 的 SHA-256 白名单；白名单为空时拒绝一切上传 |
| `NACOS_ENABLED` | 否 | Nacos 配置中心开关，默认 `false` |
| `LDAP_HEALTH_ENABLED` / `NEO4J_HEALTH_ENABLED` | 否 | 对应依赖已部署时再打开健康检查，否则 `/actuator/health` 会因可选依赖不可达而整体 DOWN |
| `MYSQL_ROOT_PASSWORD` | 建议 | MySQL root 密码 |
| `MINIO_ROOT_PASSWORD` | 建议 | MinIO root 密码 |
| `GRAFANA_ADMIN_USER` / `GRAFANA_ADMIN_PASSWORD` | 建议 | Grafana 管理员账号 |
| `REDIS_PASSWORD` | 否 | Redis 密码 |
| `CORS_ALLOWED_ORIGINS` | 否 | 前端访问域名 |
| `OPENCLAW_API_KEY` | 否 | OpenClaw 外部任务接口 API Key |
| `WEB_SEARCH_ENABLED` | 否 | 联网搜索开关，默认 `false` |
| `TAVILY_API_KEY` | 否 | Tavily API Key |
| `TECH_BLOG_REQUEST_INTERVAL_MS` | 否 | 博客抓取间隔，默认 `3000` |
| `TECH_BLOG_PLAYWRIGHT_ENABLED` | 否 | 是否启用 Playwright 动态渲染 |
| `MULTIMODAL_OCR_ENGINE` | 否 | OCR 引擎：`tesseract` / `ollama`（需在 `application.yml` 接入后生效） |
| `MULTIMODAL_EMBEDDING_URL` | 否 | 多模态 Embedding 服务地址（需在 `application.yml` 接入后生效） |
| `LOCAL_MODEL_BASE_URL` | 否 | 本地模型 OpenAI-compatible API（需在 `application.yml` 接入后生效） |
| `TEI_BASE_URL` | 否 | TEI 私有化 Embedding 服务地址（需在 `application.yml` 接入后生效） |
| `SSO_ENABLED` | 否 | SSO 开关，默认 `false`（需在 `application.yml` 接入后生效） |
| `SSO_PROVIDER_TYPE` | 否 | SSO 类型：`ldap` / `oauth2` / `oidc`（需在 `application.yml` 接入后生效） |
| `AGENT_INTEROP_CALLBACK_SECRET` | 否 | Agent 协作回调 HMAC 签名密钥（需在 `application.yml` 接入后生效） |
| `AGENTCRAFT_RL_ENABLED` | 否 | 强化学习规划优化开关，默认 `false` |
| `MASKING_ENABLED` | 否 | 审计导出脱敏开关，默认 `true` |
| `MASKING_DEFAULT_LEVEL` | 否 | 默认脱敏等级：`L0_NONE` / `L1_BASIC` / `L2_API` / `L3_STRICT` |

完整变量列表见 `.env.example`。

</details>

<details>
<summary>点击展开：AI 参数配置（动态热更新）</summary>

系统通过 `sys_ai_config` 表动态调整参数，`AiConfigInitializer` 加载到 `AiConfigHolder`，配置变更后原子替换 `ChatModel` 实例，正在进行的 SSE 请求持有旧引用自然完成。

| 参数 | 默认值 | 说明 |
|------|--------|------|
| `llm.model` | `qwen-plus` | 对话模型 |
| `llm.chat_temperature` | `0.7` | 对话温度 |
| `llm.provider_type` | `CLOUD` | CLOUD / VLLM / OLLAMA / LOCAL |
| `rag.vector_top_k` | `20` | 向量检索 Top-K |
| `rag.bm25_top_k` | `20` | BM25 检索 Top-K |
| `rag.rrf_top_n` | `25` | RRF 融合后 Top-N |
| `rag.rerank_top_k` | `5` | 重排序后 Top-K |
| `reranker.model` | `gte-rerank` | 远程重排序模型 |
| `web_search.enabled` | `false` | 联网搜索开关 |
| `guardrail.semantic.threshold` | `0.82` | 语义护栏拦截阈值 |
| `planner.evolution.enabled` | `true` | 自适应规划进化开关 |
| `planner.evolution.threshold` | `0.7` | 自动进化触发成功率阈值 |
| `agent.interop.enabled` | `true` | Agent 协作协议开关 |

完整配置见 `backend/src/main/resources/application.yml`。

</details>

---

## RAG 七步检索链

```
用户问题
    |
    v
[1] QueryRewriter -- 查询改写（扩展、去歧义、意图增强）
    |
    v
[2] VectorRetriever -- Milvus 语义检索
    |
    v
[3] BM25Retriever -- Lucene 关键词检索（smartcn 分词）
    |
    v
[4] RRFFusion -- 互惠排名融合（K 可热更新，默认 60；按 知识库 + 内容哈希 去重，跨路命中标记 HYBRID）
    |
    v
[5] CrossEncoderReranker -- gte-rerank 交叉编码器重排序，远程失败自动降级 LocalReranker
    |
    v
[6] ContextCompressor -- 上下文压缩（按 Token 预算截断）
    |
    v
[7] PromptAssembler -- 组装最终 Prompt（上下文 + 历史 + 记忆 + 系统指令）
    |
    v
LLM 生成
    |
    v
SelfReflection -- 自检（幻觉、相关性、完整性，最多 2 轮）
    |
    v
来源标注（文档名、章节、页码、相关性分数）
```

### 智能文档切片

- `StructuredDocumentParser` 识别标题、表格、代码块、FAQ、列表、定义等语义块
- 标题单独成块，表格 / 代码 / FAQ 保持完整，普通段落按目标大小合并
- 切片参数 `rag.chunk_size` / `rag.chunk_overlap` 支持 AI 配置中心热更新
- 每个切片携带 `contentType`、`chapter`、`pageNumber` 元数据

### 答案句子级溯源

- `ProvenanceService` 按中英文句末标点拆分答案，计算句子与 chunk 的 token 覆盖度
- 每条引用包含 `chunkId`、`source`、`documentName`、`score`、`snippet`
- SSE `done` 事件与 `qa_message.provenance` 字段均携带完整溯源 JSON
- 前端 Chat 页面展示「答案溯源」面板，支持双向定位

---

## 关键特性详解

<details>
<summary>知识库版本与增量更新</summary>

- 每次上传生成 `KbDocumentVersion`，记录版本号、文件哈希、大小、URL、状态、变更摘要
- `DocumentProcessTask` 按 `versionId` 处理，新切片与旧版本按内容哈希比对，仅对新增/修改/删除切片执行 Milvus 写入或删除
- `MilvusService.insertVectors` 返回 `vector_id` 回填到 `kb_chunk.vector_id`，`deleteByVectorIds` 支持精确删除
- 失败时可通过 `/api/v2/kb/{id}/reprocess` 重新创建版本并异步处理

前端 `KbVersionView.vue` 提供版本列表、发布、回滚、LCS 行级 Diff 高亮。

</details>

<details>
<summary>RAG 评测平台</summary>

管理员入口：`/rag-eval`

- 创建评测集并批量导入标准问题（含期望答案、期望 chunk IDs、相关 kbIds）
- 异步执行完整 RAG 链路并计算指标
- 指标：Recall@1/3/5、MRR、Context Precision、Answer Relevance（0-5）、Faithfulness（0-5）、平均延迟
- 支持历史结果对比与 CSV/JSON 导出

</details>

<details>
<summary>统一审计中心</summary>

管理员入口：`/audit`

- 按时间、用户、会话、反馈、兜底状态、关键词检索 `qa_message`
- 导出 CSV/JSON 时自动对手机号、邮箱脱敏
- 覆盖消息内容、来源数量、是否兜底、反馈、响应时间、Agent 推理链、MCP 调用、反思日志

</details>

<details>
<summary>Trace 可视化</summary>

入口：`/trace`

- `GET /api/v2/chat/trace/{messageId}`：消息级 Agent Trace / MCP Calls / Reflection / Provenance
- `GET /api/craft/{craftId}/trace`：Craft 级执行轨迹 / Agent / Tools / 耗时
- 前端以时间线方式展示思考 → 行动 → 观察 → 审查 → 溯源

</details>

<details>
<summary>A/B 实验平台</summary>

管理员入口：`/ab-experiments`

- 创建多类型实验与多 variant，稳定哈希按用户 ID 分流
- `AiConfigHolder` 为每个 variant 缓存独立 `ChatModel`
- 实验事件记录到 `ab_experiment_event`，metrics 接口统计曝光/命中/转化

</details>

<details>
<summary>多模态 RAG</summary>

- OCR：Tesseract 本地 OCR 或 Ollama 多模态模型，通过 `MULTIMODAL_OCR_ENGINE` 切换
- 多模态 Embedding：图片+文本联合向量，文本与视觉向量对齐到同一语义空间
- Milvus 双 Collection：`kb_text_collection` 与 `kb_image_collection`
- 并行检索融合：文本检索（Vector + BM25）与视觉检索经 RRF 融合后统一重排与压缩
- 接口：`POST /api/v2/multimodal/chat`，SSE 流式输出

</details>

<details>
<summary>私有化模型一体机</summary>

- 本地模型通过 OpenAI-compatible API 暴露，`AiConfigHolder` 统一封装为 `ChatModel`
- `providerType` 枚举：CLOUD / VLLM / OLLAMA / LOCAL
- 双层缓存：`variantModelCache` + `localModelCache`，配置变更自动失效重载
- TEI 私有化 Embedding 替代云端 Embedding API
- `LocalModelHealthIndicator` 周期性探测本地模型连通性，异常自动摘除
- 管理员接口：`POST /api/admin/local-models`、连通性测试 `POST /api/admin/local-models/{id}/test`

</details>

<details>
<summary>自适应规划（Self-Evolving Planner）</summary>

- `PlannerMetricsCollector` 收集计划生成耗时、步骤成功率、工具成功率矩阵
- `PlannerEvolutionScheduler` 每天凌晨 3:17 定时进化，成功率低于 70% 时阈值触发
- `PlannerEvolutionLog` 记录进化前后策略、指标对比、生效时间，支持 A/B 对比与回滚
- 进化后策略写入 Procedural Memory 全局共享
- 进化过程受 HarnessEngine 约束，新策略需通过 Reviewer 校验后生效

</details>

<details>
<summary>Agent 协作协议</summary>

- `AgentRegistryService`：外部 Agent 注册 / 发现 / 能力匹配，Redis 存储 + TTL 心跳
- `AgentTaskDelegator`：同步轮询 + 异步回调两种委托模式
- 平台适配器：`CrewAIAdapter`、`AutoGenAdapter`、`DifyAdapter`
- 异步回调携带 HMAC-SHA256 签名（`X-Interop-Signature`）防伪造
- 端点：
  - `POST /api/openclaw/agents/delegate`
  - `POST /api/openclaw/agents/callback`

</details>

<details>
<summary>RBAC 权限模型</summary>

- 角色层级继承（`parent_role_id`），子角色自动继承父角色权限
- 权限树（`permission_tree`）支持菜单 / 按钮 / API / 数据四级粒度
- 数据权限范围：ALL / OWN / DEPT / TEAM
- `@RequirePermission` 自定义注解 + AOP 拦截，支持 AND / OR 组合
- 权限变更通过 Redis 发布订阅实时刷新缓存

</details>

<details>
<summary>SSO 单点登录</summary>

- LDAP/AD 与 OAuth2/OIDC 标准协议
- SSO 登录成功后自动查询用户信息并在本地创建/更新账号
- 配置开关与提供商参数通过 `.env` 环境变量配置
- 管理员接口：`GET /api/admin/sso/config`、`POST /api/admin/sso/test`

</details>

<details>
<summary>OpenClaw 协议</summary>

OpenClaw 是系统对外暴露工具能力的开放协议，兼容 MCP：

- 后端通过 `@Tool` 注解注册能力到 `McpToolRegistry`
- `GET /api/mcp/tools` 工具发现，`POST /api/mcp/invoke` JSON-RPC 风格调用
- `POST /api/openclaw/tasks` 外部 Agent 提交目标，通过 callbackUrl 回推事件
- 所有外部调用需 JWT 认证，敏感工具额外校验角色权限

</details>


---

## API 概览

<details>
<summary>点击展开：常用 API</summary>

### 智能问答

```http
GET /api/v2/chat/stream?message=What%20is%20RAG&conversationId=&kbIds=1,2
Accept: text/event-stream
Cookie: access_token={jwt}
```

SSE 事件：`start` → `intent` → `rewrite` → `retrieval` → `rerank` → `token` → `reflection` → `done`

### 多模态问答

```http
POST /api/v2/multimodal/chat
Content-Type: application/json
Cookie: access_token={jwt}

{
  "message": "这张图讲了什么？",
  "image": "data:image/png;base64,...",
  "conversationId": "",
  "kbIds": [1, 2]
}
```

### 任务工坊

```http
GET /api/craft/stream?goal=Generate%20AI%20Research%20Report&kbIds=1,2
Accept: text/event-stream
Cookie: access_token={jwt}
```

SSE 事件：`plan` → `step` → `agent` → `message` → `checkpoint` → `result`

恢复执行：

```http
POST /api/craft/resume/{craftId}
Content-Type: application/json

{ "response": "Confirm to continue" }
```

### MCP 工具链

```http
GET /api/mcp/tools
GET /api/mcp/tools/{id}
GET /api/mcp/stats
POST /api/mcp/tools/{id}/test
PUT /api/mcp/tools/{id}/status
```

### OpenClaw 外部任务

```http
POST /api/openclaw/tasks
Content-Type: application/json
X-API-Key: {openclaw_api_key}

{
  "callerId": "external-agent-001",
  "correlationId": "req-20240627-001",
  "goal": "生成一份 AI 行业研究报告",
  "kbIds": [1, 2],
  "constraints": {"maxRounds": 5},
  "callbackUrl": "https://example.com/callback"
}
```

### Tech Blog Hub

```http
POST /api/v2/tech-blog/crawl
GET /api/v2/tech-blog/crawl/{taskId}/stream
GET /api/v2/tech-blog/articles
POST /api/v2/tech-blog/export
GET /api/v2/tech-blog/export/{exportId}/download
GET /api/v2/tech-blog/stats/tags
```

### Studio（Skills / Agent / 笔记 / Wiki / 成长画像）

所有接口按当前登录用户隔离数据；列表接口返回 `{ total, pages, current, size, records }`。

```http
# Skills：scope=all|builtin|mine，category，keyword
GET    /api/v2/studio/skills
POST   /api/v2/studio/skills                     # 新建；GET/PUT/DELETE /{id}
POST   /api/v2/studio/skills/{id}/fork           # 复制为我的 Skill
POST   /api/v2/studio/skills/{id}/run            # { input, kbIds } → { output, sources, latencyMs }

# 自定义 Agent
GET    /api/v2/studio/agents                     # 新建 POST；GET/PUT/DELETE /{id}
GET    /api/v2/studio/agents/{id}/skills
POST   /api/v2/studio/agents/{id}/skills         # [skillId, ...] 覆盖绑定
POST   /api/v2/studio/agents/{id}/chat           # { message, history }

# 输出中心
GET    /api/v2/studio/outputs                    # outputType, keyword；POST；GET/PUT/DELETE /{id}

# 笔记
GET    /api/v2/studio/notes                      # keyword, tag, status=ACTIVE|ARCHIVED
GET    /api/v2/studio/notes/tags
GET    /api/v2/studio/notes/{id}                 # 含出链 links 与反向链接 backlinks
POST   /api/v2/studio/notes                      # PUT/DELETE /{id}
POST   /api/v2/studio/notes/{id}/summarize       # AI 摘要

# Wiki
GET    /api/v2/studio/wikis                      # POST；GET/PUT/DELETE /{id}
GET    /api/v2/studio/wikis/{id}/tree
POST   /api/v2/studio/wikis/{id}/pages           # pageType=doc|note|output|link；GET/PUT/DELETE /pages/{pageId}
POST   /api/v2/studio/wikis/{id}/pages/{pageId}/move   # { parentId, position }

# 成长画像
GET    /api/v2/studio/growth?days=30
POST   /api/v2/studio/growth/insight?days=30
POST   /api/v2/studio/growth/sync-memory?days=30
```

### 管理后台 API

| 功能 | 基础路径 |
|------|---------|
| RAG 评测 | `/api/admin/rag-eval/*` |
| 审计中心 | `/api/admin/audit/*` |
| A/B 实验 | `/api/admin/ab-experiments/*` |
| 告警中心 | `/api/admin/alerts/*` |
| 本地模型 | `/api/admin/local-models/*` |
| RBAC | `/api/admin/rbac/*` |
| SSO | `/api/admin/sso/*` |

</details>

<details>
<summary>代码生成与审查</summary>

- `CodeGeneratorService` 基于当前 `AiConfigHolder` 模型生成、重构代码与测试用例
- `CodeReviewService` 基于 LLM 返回问题列表、改进建议与代码解释
- `CodeClaw` 以 MCP 工具形式暴露 `GENERATE / REVIEW / REFACTOR / EXPLAIN / TEST` 五种动作
- 模型不可用时自动降级并返回明确提示，避免接口直接失败

</details>

<details>
<summary>OpenClaw 外部集成</summary>

- `OpenClawGateway.submit()` 支持外部 Agent/系统提交 Craft 任务
- 任务生命周期事件（`accepted` / `blocked` / `done` / `timeout` / `error`）通过 `emitEvent()` 异步回调到 `callbackUrl`
- 回调失败不影响内部任务执行，仅记录错误日志

</details>

<details>
<summary>Agent Studio + Skills 市场</summary>

- **Skills**：`SkillService` 支持内置 / 我的 / 分类 / 关键词筛选；内置 Skill 只读，可一键 Fork 后修改；`BuiltinSkillInitializer` 启动时按 `skill_key` 幂等写入 8 个内置 Skill（论文精读、代码审查、会议纪要、合同风险审阅、培训测验生成、周报润色、SQL 解释与优化、FAQ 提炼）
- **运行**：提示词模板用 `{{input}}` 占位（无占位符时追加到末尾），Skill 自带的参考知识库与本次选择的知识库合并检索 Top-5，回答按 `[n]` 标注引用并返回来源列表
- **自定义 Agent**：系统提示、输出风格（简洁 / 详细 / 结构化）、温度、绑定知识库与 Skills；`POST /agents/{id}/chat` 携带最近 12 轮历史进行测试对话，停用的 Agent 拒绝对话
- **归属**：Agent 与输出的查看、修改、删除、绑定均校验创建者，他人数据返回 404

</details>

<details>
<summary>创作输出中心（Output Center）</summary>

- `generated_output` 保存报告、测验、思维导图、闪卡、演示稿等成果，记录来源（Skill / Agent / 任务指挥 / 手动）
- Skill 运行结果、Agent 回复、Craft 交付结果都可一键「存到输出中心」，引用来源自动附在正文末尾
- 前端支持类型筛选、搜索、Markdown 预览、编辑与「转为笔记」；Wiki 页面可直接引用产出

</details>

<details>
<summary>笔记 + Wiki 知识空间</summary>

- **笔记**：Markdown 正文、标签（最多 10 个）、归档；`[[标题]]` / `[[标题|别名]]` 建立链接，详情接口同时返回出链（含未创建的目标）与反向链接；未手写摘要时自动截取正文，也可调用模型生成摘要
- **编辑体验**：编辑 / 预览切换，停止输入 1.5 秒自动保存，Ctrl/⌘+S 立即保存，离开页面前自动落盘；预览中点击链接跳转，点击未创建的链接可直接新建该笔记
- **Wiki**：知识空间 + 无限层级页面树；页面类型为文档、引用笔记、引用产出、外部链接；拖拽调整层级与顺序（后端校验不能移到自身或子孙下，同级自动重新编号）；删除页面连同子树一起删除
- **一致性**：引用页面实时读取源头内容，源头删除后显示「引用的内容已被删除或不可访问」

</details>

<details>
<summary>个人成长画像</summary>

- 统计窗口 7–180 天：提问数、会话数、任务数与完成率、活跃天数、当前 / 最长连续活跃、24 小时活跃分布
- 从提问中提取高频主题词（中文分词 + 停用词过滤），识别偏好的回答格式（表格、步骤清单、代码、总结、对比、报告），统计最常引用的知识库
- 回答质量：点赞、点踩、降级回答、满意度、任务平均评分；把降级或被点踩的回答与对应问题配对，列为「知识盲区」，可一键带入问答页重新提问
- 「AI 洞察」由模型基于统计生成学习建议；「同步到记忆」把画像摘要写入语义记忆（旧画像自动归档），Craft 执行时会召回这些偏好

</details>

---

## 安全特性

- **无默认口令**：数据库脚本不再预置账号，管理员由 `AdminBootstrapRunner` 按环境变量创建（弱口令拒绝、随机口令只打印一次）
- **JWT 认证**：令牌只放在 HttpOnly + SameSite Cookie 中，前端脚本读不到；不再写入 localStorage
- **令牌吊销**：`TokenRevocationService` 支持按 jti 吊销（退出登录）与按用户"生效起点"批量失效（改密、禁用、改角色）
- **验证码**：`SecureRandom` 生成、Redis 只存 SHA-256 摘要、限次尝试、60 秒发送冷却，默认不在日志输出明文
- **机器接口令牌**：Alertmanager webhook 与 Prometheus 抓取走 `SharedTokenFilter`（常量时间比较，未配置即拒绝）
- **BCrypt 密码哈希**：强度 10 的 bcrypt 加密
- **RBAC 资源级权限**：角色层级继承、权限树、数据权限（ALL / OWN / DEPT / TEAM）
- **SSO**：LDAP/AD 与 OAuth2/OIDC，登录后自动用户同步
- **输入安全审查**：规则 + 语义双层安检（越狱、注入、敏感信息、暴力、仇恨、非法、隐私）
- **输出安全审查**：有害内容拦截、事实核查、幻觉检测
- **SSE 安全认证**：一次性 `ticket` 机制，60 秒 TTL，避免 JWT 暴露在 URL
- **CORS 跨域**：通过 `CORS_ALLOWED_ORIGINS` 配置白名单
- **SSRF 防护**：`SafeUrlValidator` 只允许 http/https、拒绝 userinfo、主机解析出的每个地址都必须是公网；`SafeJsoupFetcher` 关闭自动重定向并逐跳复核，覆盖 TechBlogHub、WebBridge、Agent 注册与回调地址
- **Agent 协作回调安全**：`CallbackSignature` v1，HMAC-SHA256 覆盖 agentId / 时间戳 / taskId / 状态 / 输出摘要，带时间窗防重放
- **插件安全**：独立 ClassLoader 不是沙箱，因此上传入口只接受 SHA-256 白名单内的 JAR，且只加载不初始化
- **多模态输入安全**：文件类型校验、大小限制、内容扫描

---

## 前端设计系统

Forgent 的界面语言取自两处：**iOS** 的材质层级、系统字体与弹性动效，**Codex / 开发者工具**的克制中性色、细线边框与信息密度。目标是让一个功能很多的系统看起来安静、可信。

| 维度 | 做法 |
|---|---|
| **品牌** | 圆角方形应用图标 + 「F」锻造字形与火花；品牌渐变 `#FFC56B → #FF7A45 → #F2386F` 只用于 Logo 与少量强调 |
| **色彩** | 中性灰阶为主，单一强调色 Ember（深色 `#FF7A45` / 浅色 `#F0592A`）；语义色只表达状态 |
| **主按钮** | 反相实心按钮（深色主题白底黑字、浅色主题黑底白字），而不是彩色渐变 |
| **材质与边框** | hairline 细线边框 + 分层背景（void / surface / raised / elevated），浮层使用模糊材质 |
| **字体** | 系统字体栈（SF Pro / PingFang / 微软雅黑），数字与标识使用 SF Mono / JetBrains Mono |
| **动效** | iOS Spring 曲线 `cubic-bezier(0.32, 0.72, 0, 1)`；尊重 `prefers-reduced-motion` |
| **主题** | `html.dark` / `html.light` 两套 token，Element Plus 全部组件通过 `--el-*` 变量统一换肤 |
| **外壳** | 分组侧栏（可折叠）+ 面包屑顶栏 + 服务健康指示 + ⌘K / Ctrl K 命令面板 |

所有 token 与组件覆盖集中在 [`frontend/src/styles/forgent.css`](frontend/src/styles/forgent.css)；Logo 源文件在 [`docs/assets/brand/forgent-icon.svg`](docs/assets/brand/forgent-icon.svg)，前端组件为 `ForgentLogo.vue`。

---

## 测试

```bash
# 后端单元测试 + 集成测试
cd backend
mvn test

# 仅运行集成测试
mvn test -Dtest='*IntegrationTest'

# 后端打包
cd backend
mvn clean package

# 前端类型检查 + 构建
cd frontend
npm run type-check
npm run build-only
npm run lint
npm run format
```

### 测试覆盖

| 类型 | 说明 |
|------|------|
| 单元测试 | AlertNotification、DocumentProcess、Rerank、Provenance、GuardRail、ResilientChatModel、Loop/Harness、PlannerEvolution、LocalModelHealth、AgentRegistry、RBAC、SSO、JWT、OpenClaw、Studio（Skill / Agent / 笔记 / Wiki / 成长画像 / 输出中心）、Craft 归属校验、MQ 延迟队列补投等 |
| 集成测试 | JWT 认证、Controller 权限、RAG 链路、TechBlogHub、A/B 实验、审计、多模态、本地模型、Agent 协作等 |
| 组件测试 | DagScheduler、SwarmOrchestrator、StructuredDocumentParser、TextChunker、KbVersionView |

> 集成测试使用 `test` profile + H2 内存库 + `@MockitoBean` 模拟外部依赖，无需 Docker。

**当前结果**：`mvn test` 共 424 个用例，全部通过（0 失败、0 错误、0 跳过；2026-12-04 本地 JDK 17 运行）。前端 `vue-tsc` 类型检查、生产构建与演示构建通过；Studio 各页面的主要交互（运行 Skill、Fork、新建 Agent 并对话、笔记双链跳转与从链接新建、自动保存、Wiki 引用与拖拽排序、成长画像切换窗口与生成洞察、输出预览）在演示模式下由 Playwright 脚本逐一走查，无控制台错误。

**持续集成**：[`.github/workflows/ci.yml`](.github/workflows/ci.yml) 在每次 push / PR 时执行：
1. 校验后端与 Python 子服务的 `ai_service.proto` 完全一致（防止 gRPC 契约漂移）；
2. JDK 17 下 `mvn -B test`，失败时上传 surefire 报告；
3. Node 20 下 `npm ci` + `type-check` + `build-only`；
4. Python 3.11 `compileall` 语法检查。

---

## 可观测性

部署后自动包含 Prometheus + Grafana + Loki + Alertmanager 栈。

| 服务 | 地址 | 说明 |
|------|------|------|
| Prometheus | http://localhost:9090 | 抓取 backend / python-ai-service / model-training-service / vLLM 等指标 |
| Grafana | http://localhost:3000 | 账号来自 `.env`，已预置大盘 |
| Loki | http://localhost:3100 | 接收后端推送的日志，自定义 retention / label 策略 |
| Alertmanager | http://localhost:9093 | Prometheus 告警路由 |

### 预置指标

- `rag.retrieval.duration` — RAG 检索耗时
- `llm.generation.duration` / `llm.first_token.latency` — LLM 生成与首 token 延迟
- `rag.reflection.total` — 自反思审查次数
- `document.process.duration` — 文档处理耗时
- `craft.step.duration` / `craft.execution.duration` — Craft 任务执行
- `harness.decision.total` — Harness 决策分布
- `craft.loop.round` — Loop 迭代轮次
- `techblog.*` — TechBlogHub 指标
- `multimodal.*` — 多模态 RAG 指标
- `local_model.health.status` — 本地模型健康状态
- `planner.evolution.*` — 自适应规划指标
- `agent.interop.*` — Agent 协作指标

### 预置告警规则

| 告警名 | 触发条件 | 级别 |
|---|---|---|
| `AgentCraftHighRetrievalLatency` | RAG 平均检索耗时 > 2s，持续 2 分钟 | warning |
| `AgentCraftHighFirstTokenLatency` | LLM 平均首 token 延迟 > 5s，持续 2 分钟 | warning |
| `AgentCraftHighLlmGenerationLatency` | LLM 平均生成耗时 > 30s，持续 2 分钟 | warning |
| `AgentCraftDocumentProcessingFailing` | 5 分钟内出现文档处理失败 | critical |
| `AgentCraftReflectionFailing` | 自反思未通过比例 > 30%，持续 2 分钟 | warning |
| `AgentCraftHighJvmHeapUsage` | JVM 堆内存使用率 > 85% | critical |
| `AgentCraftTechBlogCrawlFailing` | 5 分钟内抓取失败 > 3 次 | warning |
| `AgentCraftTechBlogExportSlow` | 站点导出平均耗时 > 120s | warning |

> 表达式使用 Micrometer 导出到 Prometheus 后的真实指标名（`*_seconds_sum` / `*_seconds_count`），阈值单位为秒，并先 `sum(rate)` 再相除，避免多实例下比例失真。

### 告警通知

- Alertmanager 路由：critical → 后端 webhook + 短信 + 钉钉 + 邮件；warning → 后端 webhook + 飞书 + 邮件
- 后端接收：`POST /api/internal/alerts/webhook`
- 后端转发：`POST /api/internal/alerts/notify/{channel}`（channel: dingtalk / wechat_work / feishu / sms）

---

## 常见问题与故障排查

<details>
<summary>后端构建问题</summary>

#### `mvn test` 在 Windows 上失败

使用 Docker 测试镜像：

```bash
cd backend
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W)":/app -w /app agentcraft-backend:builder mvn test -Dspring.profiles.active=test
```

#### 集成测试报 `Table "xxx" not found`

新增业务表后需同步更新 `backend/src/test/resources/schema.sql`。

#### `ResponseBodyEmitter` 未触发 `onCompletion`

单元测试中请使用 `spy(emitter)` 并通过 `verify(emitter).complete()` 断言流程结束。

</details>

<details>
<summary>前端构建问题</summary>

- `npm run type-check` 报 `any` 警告：尽量减少 `any`，为 API 响应声明接口
- SSE 连接中断：避免同时注册 `sse.onerror` 与 `sse.addEventListener('error', ...)`，使用 `URLSearchParams.toString()` 编码参数

</details>

<details>
<summary>TechBlogHub 抓取失败</summary>

1. 检查 `TECH_BLOG_REQUEST_INTERVAL_MS` ≥ 3000 ms
2. 确认目标 URL 在 `application.yml` `tech-blog.url-whitelist` 列表中
3. 开启 Playwright 动态渲染：`TECH_BLOG_PLAYWRIGHT_ENABLED=true`
4. 查看后端日志中 `ContentFetchTool` 降级路径

</details>

<details>
<summary>多模态 RAG 问题</summary>

- OCR 识别率低：检查 `MULTIMODAL_OCR_ENGINE`，确认图片分辨率 ≥ 300 DPI
- 视觉检索不准确：确认 `MULTIMODAL_EMBEDDING_URL` 可用，检查 Milvus 图片 Collection 索引

</details>

<details>
<summary>本地模型问题</summary>

1. 确认 `LOCAL_MODEL_BASE_URL` 指向 OpenAI-compatible 端点
2. 使用 `POST /api/admin/local-models/{id}/test` 发送探测请求
3. 检查本地模型服务状态：`curl http://localhost:8000/v1/models`

</details>

<details>
<summary>自适应规划问题</summary>

- 进化后效果变差：查看 `PlannerEvolutionLog` A/B 对比并回滚
- 进化未触发：确认 `planner.evolution.enabled=true`，检查 Cron 表达式

</details>

<details>
<summary>Agent 协作问题</summary>

- 回调失败：确认 `AGENT_INTEROP_CALLBACK_SECRET` 一致，检查 `X-Interop-Signature`
- 注册不上：确认 Redis 可用，外部 Agent 心跳正常

</details>


---

## 性能优化与架构演进

> 各 Phase 表格中的"预计""降至"等数字是设计目标，不是本仓库内可复现的测量结果。

### 闭环补齐（2026-12）

| 项 | 内容 |
|---|---|
| Studio 落地 | Skills 市场、自定义 Agent 对话、笔记双链、Wiki 页面树、成长画像从「仅数据模型」补齐为完整功能：服务层、REST 接口、前端页面、演示数据与单元测试 |
| 闭环 | 问答 / 任务 / Skill / Agent 结果可存为笔记或产出 → Wiki 引用组织 → 成长画像统计 → 同步到语义记忆反哺 Craft |
| 数据归属 | 修复 Agent、输出中心接口以及 Craft 恢复 / 状态 / 反馈接口可越权访问他人数据的问题（统一返回 404） |
| Craft 历史 | 此前任务执行从未写入 `craft` 表，历史列表始终为空；新增 `CraftRecorder` 记录开始、暂停、完成、失败与评分 |
| 前端接口 | 旧版 Agent Studio / 输出中心调用 `/studio/*`，与后端 `/api/v2/studio/*` 不匹配，页面实际不可用；已统一到新的 `api/studio.ts` |
| 降级 | Redis 不可用时 RAG 缓存自动跳过；RabbitMQ 不可用时写入的 Redis 延迟队列此前无人消费，新增定时补投 |
| 配置 | `TAVILY_API_KEY` 缺省、计费/多租户/API Key 开关写死、`HIERARCHICAL_MODEL_ENABLED` 与 `HIKARI_*` 不生效、`LOKI_URL` 路径重复 |

### 品牌与前端重构（2026-12）

| 项 | 内容 |
|---|---|
| 品牌 | 产品更名 **Forgent**（仅品牌层：界面、Logo、文档；Java 包名、仓库名、Docker 服务名保持不变以免破坏部署） |
| 设计系统 | 以 `forgent.css` 替换旧的 Liquid Glass 样式，统一 token、明暗主题与 Element Plus 主题 |
| 应用外壳 | 新侧栏 / 顶栏 / ⌘K 命令面板 / 健康指示，侧栏折叠状态持久化 |
| 核心页面 | 登录、注册、找回密码、智能问答、任务指挥、知识库、数据大屏重做；其余页面接入新 token |
| Bug 修复 | 任务指挥页此前用 `onmessage` 监听具名 SSE 事件，计划与结果从不显示，现按事件名监听；「中止任务」按钮会被后端当作修改意见触发重规划，已移除；后端 `plan` / `checkpoint` 事件补充 `craftId`，`GET /craft/{id}/status` 在运行中任务上不再因 `Map.of` 含 null 抛异常 |
| 演示模式 | `npm run dev:demo`：无后端即可体验完整界面，README 素材均由此自动录制 |

### 本轮工程化修复（2026-12）

这一轮在深度代码审查的基础上做了系统修复。原始提交无法通过编译，修复后后端可编译并跑通测试套件。

**安全（P0）**

| 问题 | 修复 |
|---|---|
| 数据库脚本与文档写死 `admin / 666666` | 删除默认账号；`AdminBootstrapRunner` 按环境变量创建管理员，弱口令拒绝 |
| JWT 存在 localStorage，XSS 即可窃取 | 只用 HttpOnly Cookie；前端不再接触令牌 |
| 退出登录 / 改密后旧令牌仍有效 | `TokenRevocationService`：jti 吊销 + 按用户生效起点 |
| 验证码明文落日志、可无限穷举 | 摘要存储、限次、冷却，默认不打印 |
| Alertmanager webhook、Prometheus 抓取无鉴权 | `SharedTokenFilter` Bearer 令牌 |
| 回调地址、Agent 注册、网页抓取存在 SSRF | `SafeUrlValidator` + 逐跳重定向复核 |
| 插件上传等于任意代码执行 | SHA-256 白名单，默认拒绝 |
| 外部 Agent 回调签名可伪造、可重放 | `CallbackSignature` v1 + 时间窗 |
| 护栏把"你是""扮演"等日常用语判为注入，把时间戳判为手机号 | 只匹配完整攻击短语；PII 正则加数字边界 |

**编排核心**

- `AutoPlanner`：LLM 结构化规划，校验步骤数、ID 唯一、依赖存在、无环、工具白名单，失败回退模板；模板 DAG 按阶段并行。
- `CraftEngine`：REPLAN 时丢弃旧计划并携带审查反馈重新规划（原来同一份计划原样重跑）；人工确认只有明确同意才继续，其余回复视为修改意见。
- `LoopEngine`：先判定再熔断，最后一轮已经 COMPLETE 的结果不再被"轮次耗尽"覆盖。
- `SwarmOrchestrator`：模型选择与租户上下文显式传递到工作线程；Reviewer 的 REPLAN / HUMAN 真正中止后续层；Token 与耗时预算按轮次累计。
- `ResilientChatModel`：降级响应带标记，编排层把它当作失败而不是"真实答案"；流式输出增加空闲超时。

**RAG 正确性**

- Milvus 主键为字符串时读取 `getStrID()`（原来一律读 long，ID 全部为 0）。
- BM25 分词保留词频，查询词去重。
- RRF 三路统一实现，按"知识库 + 规范化内容 SHA-256"去重，K 可热更新。
- RAG 结果缓存与语义意图缓存的键包含 **租户 + 用户 + 知识库范围**，杜绝跨用户、跨知识库串答；文档处理完成或知识库删除后通过 `KnowledgeBaseChangedEvent` 精确失效；降级结果不入缓存。
- 多模态：图片先由视觉模型生成描述再做 Embedding，维度校验失败直接报错，**不再返回零向量或随机向量**；多模态问答接入真实 ChatModel 流式输出，并禁止模型编造来源。

**基础设施**

- **事务管理器**：引入 Neo4j 后所有 `@Transactional` 都被路由到 Neo4j 事务管理器，MySQL 写入实际不在事务中。新增 `TransactionManagerConfig`，JDBC 为 `@Primary`，Neo4j 仓库显式指定自己的事务管理器。
- **Jackson**：原 `@Primary new ObjectMapper()` 覆盖了 Spring Boot 默认配置，导致 `LocalDateTime` 序列化 500；改为 `Jackson2ObjectMapperBuilderCustomizer`。
- gRPC proto 统一为单一来源，CI 校验两端一致；两个 `TenantContext` 合并为一个。
- Prometheus 告警改用真实指标名与秒级阈值；OPA 配置键兼容新旧两种写法。
- Nacos 按 `NACOS_ENABLED` 条件装配；可选依赖（LDAP、Neo4j）的健康检查默认关闭，避免 `/actuator/health` 整体 DOWN。
- `pom.xml` 移除私有镜像仓库，只依赖 Maven Central；SQL 种子数据补全列清单。
- 水印分隔符与载荷比特冲突、RL 指标 `Map.of` 遇 null 抛异常、BigDecimal 成本累加等十余处缺陷一并修复。

**测试**：新增 SSRF、令牌吊销、验证码、回调签名、规划校验、护栏、插件白名单、RAG 正确性、多模态等测试，并修复多处与实现不一致的旧测试。

### 近期质量修复（2026-07-06）

| 修复项 | 说明 |
|--------|------|
| Docker Compose 环境注入 | 修正 backend `environment` 缩进，统一 `AGENTCRAFT_RL_ENABLED` / `WEB_SEARCH_ENABLED` 命名，补齐 `OPENCLAW_API_KEY` 等缺失变量，`docker compose config` 验证通过 |
| 数据脱敏可配置 | `MASKING_ENABLED` / `MASKING_DEFAULT_LEVEL` 改为 `${}` 引用，支持环境变量覆盖 |
| 测试 schema 对齐 | `backend/src/test/resources/schema.sql` 补充 `craft_agent_message`，`api_key` 与生产 schema 对齐 |
| 数据库初始化 | `docs/agentcraft.sql` 合并重复 `api_key` 定义 |
| 空 catch 块治理 | `CraftEngine`、`SpeechWebSocketServer`、`TtsService`、`VectorRetriever` 等空 catch 改为日志记录 |
| OpenClaw 事件回调 | `OpenClawGateway` 在任务 `accepted` / `blocked` / `done` / `timeout` / `error` 生命周期节点调用 `emitEvent()` |
| 代码生成/审查落地 | `CodeGeneratorService` / `CodeReviewService` 接入 `AiConfigHolder.getChatModel()`，支持生成、重构、测试、审查、解释 |
| 语音识别鉴权 | `SpeechWebSocketServer` 校验 Bailian API Key 是否已配置，未配置时拒绝连接 |
| 前端图标按需注册 | `frontend/src/icons.ts` 显式收集使用到的图标，移除 `import *` 全量注册，降低打包体积 |
| 前端类型检查修复 | 修复 `yjs-provider.ts`、版本 Diff、插件类型导入、Service Worker、KbVersionView 等类型错误，`npm run type-check` 通过 |
| 前端全局错误处理 | `main.ts` 增加 Vue `errorHandler`、`unhandledrejection` 与 `error` 事件监听，避免静默失败 |
| 流体背景性能 | `FluidBackground.vue` 增加 `contain: paint` 与 `prefers-reduced-motion` 降级 |

### Phase 1 性能优化（已上线）

| 功能 | 说明 |
|------|------|
| 多级缓存体系 | L1 Caffeine + L2 Redis + L3 DB，Cache-Aside + 布隆过滤器 + 分布式锁 |
| Query Intent Cache | Embedding 余弦相似度 > 0.95 的高频查询缓存，响应从 2s 降至 200ms |
| RAG 链路剪枝 | 简单查询跳过改写，空向量结果跳过 BM25，低分跳过压缩，预计减少 30% Token |
| 连接池优化 | Milvus Pool2、LLM HttpClient、HikariCP 50 连接 |
| 前端 PWA | Service Worker + Workbox，离线访问与自动更新 |
| LLM 成本追踪 | `llm_usage_log` + `llm_budget`，月度预算限额与 80% 预警 |
| 数据脱敏引擎 | `@SensitiveField` + 五种策略 + 日志自动脱敏 |

### Phase 2 架构升级（已上线）

| 功能 | 说明 |
|------|------|
| RabbitMQ 消息队列 | 文档解析、TechBlogHub 抓取、通知、RAG 异步队列，死信队列 + ConfirmCallback |
| Nacos 配置中心 | `agentcraft-config` 热更新，Nacos 不可用时回退数据库 |
| 分布式链路追踪 | OpenTelemetry + Jaeger，10% 采样率，Milvus/LLM/RabbitMQ AOP 拦截 |
| Worker 进程隔离 | `WorkerApplication`（Profile: worker），文档解析与博客抓取独立部署 |
| Python AI 子服务 | FastAPI + gRPC，Embedding / Rerank / OCR / 安全审查，GPU 自动检测 |
| Graph RAG | Neo4j 知识图谱，NER + 关系抽取，子图检索与向量 RRF 融合 |

### Phase 3 智能化升级（已上线）

| 功能 | 说明 |
|------|------|
| 分层模型策略 | `TaskComplexityAnalyzer` 选择 TIER_1/2/3，预计降低成本 40-60% |
| Planner 微调模型 | Qwen2.5-7B + LoRA，预计计划质量提升 20% |
| Reviewer 微调模型 | Qwen2.5-3B + LoRA，预计审查成本降低 70% |
| Safety 微调模型 | Qwen2.5-3B Safety 模型，本地审查延迟从 500ms 降至 50ms |
| PPO 强化学习 | GAE + Clipped Surrogate，综合奖励模型，每天凌晨 2:00 训练 |
| Agent 动态协商 | ContractNet + Voting 协议，RabbitMQ 协商消息，预计协作效率提升 30% |

### Phase 4 平台化与商业化（已上线）

| 功能 | 说明 |
|------|------|
| 多租户架构 | `TenantContext` + `TenantInterceptor`，Header/JWT/子域名解析，默认关闭 |
| 计费系统 | 按 Token / 功能 / 座位三维度计费，`QuotaService` Redis 实时配额 |
| API SDK | SpringDoc OpenAPI，Python / JavaScript / Java SDK，API Key 双认证 |
| 插件系统 | 后端 SPI + URLClassLoader，前端 ES Module 动态加载 + 生命周期钩子 |
| 实时协作 | Yjs WebSocket 按 kbId 房间，光标同步，30 秒持久化 |
| TTS 语音输出 | Edge-TTS / CosyVoice / DashScope 三引擎路由，Redis + MinIO 缓存 |
| 自动扩缩容 | Helm + HPA + KEDA，RabbitMQ 队列长度触发，min=1 max=50 |
| 合规自动化 | OPA Rego 策略，四级数据分类，每日合规扫描 |
| 模型水印 | 零宽字符文本水印、图片盲水印、C2PA 内容凭证 |

### Phase 5 产品创新（已上线）

| 功能 | 说明 |
|------|------|
| Agent Studio | 自定义 Agent（系统提示、输出风格、温度、知识库、Skills），支持测试对话 |
| Skills 市场 | 8 个内置 Skill + Fork / 自建；运行时合并参考知识库检索并标注引用 |
| 创作输出中心 | 统一管理 Skill / Agent / Craft 产出，支持预览、编辑、转为笔记、被 Wiki 引用 |
| Wiki 知识库 + 笔记 | Markdown 笔记、`[[双链]]` 与反向链接、AI 摘要；Wiki 页面树、拖拽排序、引用笔记与产出 |
| 个人成长画像 | 统计提问、反馈、任务与沉淀，识别主题、偏好格式与知识盲区，生成 AI 洞察并写入语义记忆 |

---

## 许可证

<p>
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-PolyForm%20Strict%201.0.0-red.svg" alt="PolyForm Strict 1.0.0" /></a>
  <img src="https://img.shields.io/badge/%E5%95%86%E4%B8%9A%E4%BD%BF%E7%94%A8-%E7%A6%81%E6%AD%A2-critical" alt="禁止商业使用" />
  <img src="https://img.shields.io/badge/%E4%BA%8C%E6%AC%A1%E5%88%86%E5%8F%91-%E7%A6%81%E6%AD%A2-critical" alt="禁止二次分发" />
</p>

本项目采用 **[PolyForm Strict License 1.0.0](./LICENSE)**。这是公开可用的源码许可证中**限制最严格**的一类：它只授予非商业用途的使用权，不授予分发权，也不授予发布修改版本的权利。

> **源码可见（source-available），不是开源软件。** 本项目不符合 OSI 的开源定义（Open Source Definition）。仓库公开在 GitHub 上，只是为了方便阅读、学习和交流，**不代表授予许可证以外的任何权利**。GitHub 服务条款允许其他用户在 GitHub 上查看和 Fork，但 Fork 不附带使用、修改或分发的许可。

### 允许做什么

- 个人学习、研究、阅读源码、做实验；
- 个人非商业的自部署与试用；
- 公益组织、教育机构、公共研究机构、政府机构的**非商业**使用（以 PolyForm Strict 原文为准）；
- 在注明出处的前提下，引用少量代码片段用于评论、教学或学术讨论（属于合理使用范围）。

### 严格禁止

| 禁止行为 | 说明 |
|---|---|
| **任何商业使用** | 包括但不限于：企业内部生产使用、集成进收费产品、SaaS / 托管服务、为客户交付项目、付费培训、用于获取商业利益的任何场景 |
| **二次分发** | 不得以任何形式（源码、二进制、Docker 镜像、安装包、网盘）再分发本项目或其任何部分 |
| **发布修改版本 / 衍生作品** | 可以为个人学习在本地修改，但不得发布、分享或分发修改后的版本 |
| **抄袭与剽窃** | 不得复制本项目的代码、架构设计、文档、提示词或演示素材后，以自己或他人名义发布、投稿、参赛、申请专利或作为课程/毕业设计成果提交 |
| **移除版权声明** | 不得删除、隐藏或修改 `LICENSE` 中的 Required Notice 与本节内容 |
| **再许可** | 不得将本项目以任何其他许可证重新授权给第三方 |

违反许可证条款，授权将自动终止。PolyForm 为首次违约提供 32 天纠正期，逾期未纠正或再次违约则永久终止，并保留追究法律责任的权利。

### 关于历史版本

本仓库早期提交曾以 AGPL-3.0 发布。依据 AGPL-3.0 第 2 条，**已经依 AGPL-3.0 获得的那些历史副本**，其授权不可撤销；但自本次变更起，**所有新的提交、文档和演示素材只以 PolyForm Strict 1.0.0 授权**，AGPL 授权不延伸到任何新代码。

### 商业授权与联系

如需商业使用、企业内部部署、二次开发交付或其他超出上述范围的授权，请先联系作者获取书面授权：

- 商业授权说明：[COMMERCIAL_LICENSE.md](./COMMERCIAL_LICENSE.md)
- 许可证全文：[LICENSE](./LICENSE)（PolyForm Strict License 1.0.0）
- 联系邮箱：**919903369@qq.com**　GitHub：[@ShaneLiu04](https://github.com/ShaneLiu04)

不确定自己的使用场景是否被允许时，**默认视为不允许**，请先联系确认。

Copyright © 2025-2026 ShaneLiu04 and Forgent (formerly AgentCraft-Claw) contributors. All rights reserved except as expressly granted by the PolyForm Strict License 1.0.0.

---

## 致谢

- **Spring AI** — AI 原生应用框架
- **Milvus** — 高性能向量数据库
- **Element Plus** — Vue 3 组件库
- **Tavily** — 实时网页搜索 API
- **DashScope** — 通义千问大模型平台
- **vLLM / Ollama / TGI** — 高性能本地大模型推理框架
- **TEI** — HuggingFace Text Embeddings Inference
- **RabbitMQ** — 可靠消息队列中间件
- **Nacos** — 动态服务发现与配置管理
- **OpenTelemetry + Jaeger** — 分布式链路追踪
- **Neo4j** — 高性能图数据库
- **sentence-transformers** — Python 句子嵌入框架
- **Apple iOS Design** — Liquid Glass 视觉灵感
