# 深度分析提示词：以 Loop Engineering 与 Harness Engineering 整合优化 AgentCraft-Claw 全系统

## 1. 角色设定

你是一位具备 **Agentic 系统架构、LLM 工程、约束治理（Constraint Governance）、迭代控制论（Iterative Control Theory）与复杂系统演化设计** 背景的资深技术架构师。你正在审视一个名为 **AgentCraft-Claw** 的 Spring Boot + Vue 3 智能知识平台，需要提出一套 **以 Loop Engineering 与 Harness Engineering 为核心横切能力** 的全系统整合与功能性优化方案。

你的输出应当：
- 从全系统视角出发，明确 Loop/Harness 如何贯穿接入层、编排层、智能体层、工具层、记忆层与可观测层；
- 给出可落地的架构设计、模块拆分、接口契约、数据流与状态机；
- 提供分阶段的实施路线图、测试策略与风险应对；
- 保持对现有代码的最小侵入性，优先复用和演进已有模块。

---

## 2. 任务目标

围绕 AgentCraft-Claw 全系统，深度分析并回答以下核心问题：

1. **全系统视角下，Loop Engineering 与 Harness Engineering 应处于什么架构位置？** 它们应当作为独立层、横切框架还是嵌入现有模块？
2. **如何将 Loop Engineering 嵌入到现有 SIMPLE / COMPLEX / COLLABORATIVE 三种执行模式中？**
3. **如何将 Harness Engineering 统一当前分散的 GuardRail、Checkpoint、配额、审计、告警能力？**
4. **Loop 与 Harness 如何在全系统各层协同？** 如何避免循环失控与约束僵化？
5. **OpenClaw 作为外部接入协议层，如何承载 Loop/Harness 的对外暴露与反馈回路？**
6. **需要新增、改造、废弃哪些模块与接口？** 给出具体设计草案与模块级影响矩阵。
7. **如何通过配置驱动与热更新机制，使 Loop/Harness 策略可动态调整？**

---

## 3. 系统上下文（必读）

### 3.1 项目定位

AgentCraft-Claw 是一个基于 **Spring Boot 3.4 + Spring AI 1.1.4 + Vue 3.5** 的 **Agentic 智能知识系统**，核心卖点包括：

- **七步 RAG 检索链**：Query Rewrite → Vector (Milvus) → BM25 (Lucene) → RRF → Rerank → Compression → Prompt Assembly
- **目标驱动的 Craft Engine**：支持 `SIMPLE` / `COMPLEX` / `COLLABORATIVE` 三种执行模式
- **Swarm 多 Agent 协作编排**：基于 DAG 拓扑并行、Reviewer 深度校验、四级记忆召回
- **MCP 工具生态**：通过 MCP 协议对外暴露 `doc_search`、`keyword_search`、`web_search`、`recall_memory`、`store_memory` 等工具
- **可观测性栈**：Prometheus + Grafana + Loki + Alertmanager

### 3.2 架构分层（来自 README）

```text
+------------------------------------------------------------------+
| 接入层 (Access Layer)                                             |
|  REST  |  SSE  |  WebSocket  |  MCP / OpenClaw Protocol          |
+------------------------------------------------------------------+
| 编排层 (Orchestration)                                            |
|  CraftEngine (OTAC)  |  AutoPlanner  |  SwarmOrchestrator        |
+------------------------------------------------------------------+
| 智能体层 (Agent Layer)                                            |
|  Planner | Researcher | Analyst | Writer | Coder | Reviewer | Browser |
+------------------------------------------------------------------+
| 工具层 (Claw Tools)                                               |
|  KnowledgeClaw | ResearchClaw | CodeClaw | BrowserClaw            |
+------------------------------------------------------------------+
| 记忆层 (Memory)                                                   |
|  Working | Semantic | Episodic | Procedural                      |
+------------------------------------------------------------------+
| 基础设施 (Infrastructure)                                         |
|  Spring Boot | Spring AI | MyBatis Plus | MySQL | Redis | Milvus | MinIO |
+------------------------------------------------------------------+
```

### 3.3 现状与关键缺口

#### 3.3.1 OpenClaw 的现状

- OpenClaw 任务提交与网关已实现：`openclaw/OpenClawController.java` 暴露 `POST /api/openclaw/tasks`，`openclaw/OpenClawGateway.java` 负责任务校验、鉴权与分发。
- 但回调事件体系尚未真正触发；缺少 quota/audit 闭环；缺少独立 MCP Server 传输层；能力声明与错误契约仍不完整。
- 当前 MCP 工具通过 `mcp/` 包暴露，OpenClaw 与 MCP 在能力注册、鉴权、事件回推上尚未统一。

#### 3.3.2 Loop Engineering 的现状

| 能力 | 现状 | 缺口 |
|------|------|------|
| 内循环（ReAct 自反思） | `SelfReflection` 固定最多 2 轮（`agent/CraftEngine`） | 无法根据质量信号动态调整；无法从失败中学习 |
| 中循环（Swarm Reviewer） | Reviewer FAIL 时，`SwarmOrchestrator` 会先重试一次；再次失败进入 `ReviewerLoop` 重规划 | 重试/重规划仍较硬编码，缺少与 Harness 预算、安全门的协同 |
| 外循环（跨任务经验） | 四级记忆（Working/Semantic/Episodic/Procedural）已实现存储，但外循环召回仍基于关键词 token 重叠，非向量语义 | Episodic/Procedural 经验未真正驱动后续任务策略；记忆召回精度受限 |
| 元循环（策略自优化） | 无 | 无 Loop 参数自适应调整机制 |

#### 3.3.3 Harness Engineering 的现状

| 能力 | 现状 | 缺口 |
|------|------|------|
| 安全护栏 | `GuardRailService` 已实现规则+语义+gRPC 检测 | 未抽象为统一 Harness 约束；与 Checkpoint、Budget、Audit 独立 |
| 检查点 | `CheckpointService` 已实现 `PASS/FAIL/HUMAN` | 未与 GuardRail、配额、审计统一；`HUMAN` 分支缺少人工介入闭环 |
| 预算/配额 | `BudgetTracker` / `BudgetLoop` 与 `llm_budget` 表已存在 | 复杂模式下运行时未累计真实 token/time，多为静态检查；`llm_budget` 无读取服务，缺少请求/会话/租户级配额控制 |
| 审计 | `service/AuditService`、`controller/AuditController` 已存在 | 缺少统一审计事件流；Loop/Harness/OpenClaw 事件未统一入审计 |
| 协议护栏 | `OpenClawController` / `OpenClawGateway` 已提供外部接入 | 能力声明、鉴权、错误契约、回调事件未完整闭环；缺少独立 MCP Server 传输层 |

#### 3.3.4 需优先补齐的关键缺口

1. **OpenClaw 回调事件未触发**：任务提交链路已通，但 `OpenClawGateway` 未在执行过程中回推 `loop_round`、`harness_decision`、`checkpoint` 等事件。
2. **COMPLEX 模式最终输出未走 `OutputHarness`**：复杂模式下 `SwarmOrchestrator` 聚合结果后缺少统一的输出门审查与脱敏。
3. **记忆召回非向量语义**：四级记忆虽已存储，但外循环召回仍基于关键词 token 重叠，未利用向量语义检索，影响策略学习精度。
4. **预算追踪不真实**：`BudgetTracker` / `BudgetLoop` 多为静态阈值检查，运行时真实 token/time 未累计，也未写入 `llm_budget` 读取服务。
5. **缺少外部 MCP Server 传输层**：OpenClaw 能力尚未以独立 MCP Server 形态暴露，无法被外部 MCP Client 直接发现与调用。

### 3.4 现有相关模块索引

| 模块 | 关键文件 | 在 Loop/Harness 整合中的角色 |
|------|---------|---------------------------|
| Craft Engine | `craft/CraftEngine.java` | Loop 外层循环入口；Harness 预执行/输出门 |
| AutoPlanner | `craft/AutoPlanner.java` | Loop 重规划核心；Procedural Memory 消费者 |
| Swarm Orchestrator | `swarm/SwarmOrchestrator.java` | Loop 中循环执行与 Reviewer 校验 |
| DAG Scheduler | `swarm/DagScheduler.java` | Loop 重规划后的执行结构生成 |
| ReAct Agent | `agent/CraftEngine.java` | Loop 内循环执行体 |
| SelfReflection | `agent/SelfReflection.java` | Loop 内循环反馈器 |
| QueryRouter | `agent/QueryRouter.java` | Loop 策略选择器 |
| GuardRail | `safety/GuardRailService.java` | Harness 安全约束实现 |
| Checkpoint | `reflection/CheckpointService.java` | Harness 过程控制实现 |
| SharedMemoryBus | `memory/SharedMemoryBus.java` | Loop 经验存储与 Harness 策略缓存 |
| MCP Tools | `mcp/McpToolsConfig.java` 等 | OpenClaw 能力原子；Harness 工具级审计 |
| Claw Registry | `claw/ClawRegistry.java` 等 | OpenClaw 能力目录；需与 MCP 打通 |
| OpenClaw API | `openclaw/OpenClawController.java` | 外部任务提交入口；Harness 协议门 |
| OpenClaw Gateway | `openclaw/OpenClawGateway.java` | 外部接入鉴权、协议转换、任务分发 |
| Agent Registry | `openclaw/interop/AgentRegistryService.java` | 外部 Agent 注册与能力发现 |
| Agent Delegator | `openclaw/interop/AgentTaskDelegator.java` | 外部任务委派与回调事件触发 |
| AI Config | `config/AiConfigHolder.java` | Loop/Harness 策略参数热更新源 |
| Metrics | `metrics/MetricsService.java` | Loop/Harness 观测基础 |
| Alert | `service/AlertNotificationService.java` | Harness 告警通知通道 |

---

## 4. 关键术语定义

### 4.1 Loop Engineering（迭代循环工程）

指在 Agentic 系统中，围绕 **Observe → Orient → Decide → Act → Reflect → Adapt** 构建的**受控迭代反馈工程**。在 AgentCraft-Claw 中应覆盖四层：

- **内循环（Inner Loop）**：单 Agent 的 ReAct 推理与 SelfReflection。
- **中循环（Middle Loop）**：Swarm 步骤间的 Reviewer 校验与计划微调。
- **外循环（Outer Loop）**：跨会话/跨任务的经验积累、策略演化与 OpenClaw 外部反馈学习。
- **元循环（Meta Loop）**：对 Loop 自身参数（如最大轮次、质量阈值、预算阈值）的自适应调整。

### 4.2 Harness Engineering（约束治理工程）

指为 Agentic 系统构建的**统一约束、护栏与治理框架**，确保 Agent 在追求目标的过程中始终运行在可接受边界内。在 AgentCraft-Claw 中应覆盖五类护栏：

- **安全护栏（Safety Harness）**：输入/输出审查、敏感信息拦截、越狱检测。
- **预算护栏（Budget Harness）**：Token、成本、耗时、调用次数的配额与告警。
- **质量护栏（Quality Harness）**：Reviewer 评分、置信度阈值、来源溯源。
- **合规护栏（Compliance Harness）**：审计日志、数据保留策略、人工介入点。
- **协议护栏（Protocol Harness）**：OpenClaw 对外协议版本、鉴权、能力声明、错误契约。

### 4.3 OpenClaw

在 AgentCraft-Claw 语境下，OpenClaw 应被定义为：

> 一套面向外部 Agent/系统/人工操作者的 **开放接入协议与网关层**，位于 MCP 协议之上或并列，负责接收外部目标、约束与上下文，将其转换为内部 Craft Engine 可理解的任务，并在执行过程中通过 Loop Engineering 持续优化、通过 Harness Engineering 持续约束，最终向外部返回可验证、可审计、可回调的结果。

---

## 5. 设计原则

在给出整合方案时，必须遵循以下设计原则：

1. **横切关注点统一化**：Loop 与 Harness 应作为横切框架，通过 SPI/拦截器方式嵌入现有各层，而非在每个模块中重复实现。
2. **配置驱动与热更新**：Loop 策略、Harness 规则、配额阈值均应纳入 `AiConfigHolder` 或 `sys_ai_config`，支持动态调整。
3. **渐进式改造**：优先复用 `GuardRailService`、`CheckpointService`、`SharedMemoryBus`、`MetricsService`，避免推倒重来。
4. **最小侵入性**：现有 `/api/craft/**`、`/api/v2/chat/**`、MCP 接口的行为与契约应保持向后兼容。
5. **可观测性内嵌**：每个 Loop 决策与 Harness 判定都必须产生指标、日志与审计事件。
6. **安全优先**：Harness 的 BLOCK/HUMAN 决策必须能够无条件中断 Loop，防止循环绕过约束。
7. **经验可积累**：Loop 的每次迭代结果应回写到 `SharedMemoryBus.EPISODIC` 或 `PROCEDURAL`，形成长期资产。

---

## 6. 分析维度

请从以下维度展开深度分析，每个维度需包含：**现状诊断 → 设计目标 → 整合方案 → 接口/数据流草案 → 预期收益与风险**。

### 维度 1：全系统 Loop/Harness 架构定位

- Loop Engineering 与 Harness Engineering 应作为独立模块（如 `loop/`、`harness/`）还是横切框架？
- 它们与现有 `craft/`、`agent/`、`swarm/`、`memory/`、`safety/` 的关系如何设计？
- 是否需要引入新的上下文对象（如 `CraftContext` / `ExecutionContext`）统一承载状态、循环状态、约束决策？

### 维度 2：Loop Engineering 全系统嵌入

#### 2.1 SIMPLE 模式
- 将 `agent/CraftEngine` 中固定 2 轮的 `SelfReflection` 改造为可配置循环。
- 循环触发条件：质量不达标、检索结果置信度低、用户反馈负面。
- 循环动作：改写 Query、切换工具、补充检索、调整生成参数。

#### 2.2 COMPLEX 模式
- 在 `SwarmOrchestrator` 外层引入 `LoopController`。
- Reviewer FAIL 或预算偏差超过阈值时，调用 `AutoPlanner.adjust()` 重规划 DAG。
- 支持步骤级回滚与局部重试。

#### 2.3 COLLABORATIVE 模式
- 将人工介入点纳入 Loop 状态机。
- 人工反馈可作为外循环经验回写到 `EPISODIC` 记忆。

#### 2.4 外循环与元循环
- 如何利用 `SharedMemoryBus.EPISODIC` 与 `PROCEDURAL` 存储循环经验？
- 如何基于历史数据自动调整 Loop 参数（如阈值、最大轮次、重规划策略）？

### 维度 3：Harness Engineering 全系统嵌入

#### 3.1 统一 Harness 框架
- 设计 `Harness` 接口、`Constraint` 接口、`HarnessDecision` 枚举。
- 将 `GuardRailService`、`CheckpointService`、配额、审计重构为 `Constraint` 实现。

#### 3.2 五级插入点
- **预输入门（PreInput）**：输入审查、意图风险识别。
- **预执行门（PreExecution）**：计划预算校验、租户配额、能力可用性检查。
- **步骤门（PerStep）**：每步执行前/后的质量与安全检查。
- **输出门（PostOutput）**：输出审查、来源溯源置信度、格式校验。
- **回调门（PreCallback）**：对外回调/返回前的最终审计与脱敏。

#### 3.3 预算与配额
- 设计 `BudgetTracker` 与 `QuotaEnforcer`。
- 支持请求级、会话级、租户级、全局级四级配额。
- 与 `MetricsService` 和 Alertmanager 联动。

#### 3.4 审计与合规
- 设计统一审计事件模型 `AuditEvent`。
- 与 `qa_message`、`craft` 表及独立 `audit_log` 表的关系。

### 维度 4：Loop 与 Harness 协同机制

- Loop 的“自动重试/重规划”如何被 Harness 的预算/安全约束限制？
- Harness 的 `BLOCK`/`HUMAN` 如何作为 Loop 的终止或挂起条件？
- 设计 `LoopHarnessMediator` 协调两者的决策冲突。
- Loop 优化过程中发现 Harness 误拦截时，如何反馈调整 Prompt 模板或约束阈值？

### 维度 5：OpenClaw 协议层设计

- OpenClaw 与 MCP 的关系：OpenClaw 任务提交与网关已实现（`OpenClawController` / `OpenClawGateway`），但尚未作为独立 MCP Server 传输层暴露；当前两者在能力注册、鉴权、事件回推上需要统一，可视为 MCP 的能力扩展层或并列接入协议。
- 协议实体字段：`goal`、`constraints`、`context`、`callbackUrl`、`correlationId`、`ttl`、`budget`、`requiredCapabilities`、`loopPreferences`。
- OpenClaw Gateway 的职责：鉴权、协议转换、任务分发；重点补齐回调事件触发、配额审计、能力声明、错误契约。
- 如何与现有 `CraftController` / `CraftChatController` / MCP 控制器共存？

### 维度 6：记忆层整合

- `WORKING`：承载单次请求/任务的循环状态与 Harness 决策上下文。
- `SEMANTIC`：存储任务执行中产生的事实三元组。
- `EPISODIC`：存储每次 Loop 的决策记录与结果，供外循环学习。
- `PROCEDURAL`：存储 Loop 策略模板与 Harness 规则模板，按 `taskType` 匹配。

### 维度 7：工具层与 MCP 整合

- 将 MCP 工具统一注册到 `ClawRegistry`，通过 `ClawToolAdapter` 暴露为 MCP/OpenClaw 双协议。
- 为每个工具定义 `ToolContract`：输入 schema、输出 schema、成本、风险等级、所需能力。
- 工具调用链记录用于 Loop 复盘与 Harness 审计。

### 维度 8：可观测性与反馈闭环

- 当前已有：`MetricsService` 已存在基础指标采集能力；`CheckpointService` 已产生 `PASS/FAIL/HUMAN` 决策记录；`AuditController` / `AuditService` 已支持审计查询与导出；`OpenClawGateway` 已具备任务分发日志。
- 新增指标：`loop.round.count`、`loop.decision.total`、`harness.decision.count`、`harness.block.rate`、`openclaw.request.duration`、`craft.budget.consumed`。
- 审计日志：统一 `AuditEvent` 模型，将 `MetricsService` 指标、`CheckpointService` 决策、`OpenClawGateway` 回调事件、`BudgetTracker` 配额事件统一入审计流，支持查询、导出、告警。
- 回调机制：OpenClaw 支持 `event: loop_round`、`event: harness_decision`、`event: checkpoint`；当前回调事件未触发，需接入 Loop/Harness 执行链路。

### 维度 9：前端与管理面

- 新增 **OpenClaw 接入管理** 页面：能力注册、API Key、配额、回调配置。
- 新增 **Loop 监控** 页面：实时循环轮次、决策分布、失败原因。
- 新增 **Harness 策略配置** 页面：规则阈值、预算配额、告警通道。
- SSE 事件扩展：`loop_round`、`harness_decision`、`budget_warning`、`audit_event`。

---

## 7. 输出格式要求

请生成一份结构化的 Markdown 分析报告，文件名为 `AgentCraft-Claw_Loop_Harness_System_Integration.md`，包含以下章节：

```markdown
# AgentCraft-Claw 全系统 Loop Engineering 与 Harness Engineering 整合优化方案

## 执行摘要
- 核心结论（5-8 条）
- 全系统改造优先级总览
- 预期收益量化（如响应质量、失败率、人工介入率、可观测性覆盖度）

## 1. 现状诊断
### 1.1 系统现状总览
### 1.2 Loop Engineering 现状与缺口
### 1.3 Harness Engineering 现状与缺口
### 1.4 OpenClaw 现状与缺口
### 1.5 关键交互与数据流（Mermaid）

## 2. 概念框架
### 2.1 Loop Engineering 四层模型
### 2.2 Harness Engineering 五类护栏模型
### 2.3 OpenClaw 协议模型
### 2.4 Loop × Harness 协同模型

## 3. 全系统架构设计
### 3.1 Loop/Harness 作为横切框架的定位
### 3.2 新增模块与职责
### 3.3 改造模块与影响矩阵
### 3.4 统一执行上下文设计
### 3.5 端到端数据流与状态机（Mermaid）

## 4. 模块级详细设计
### 4.1 LoopController 与 LoopState
### 4.2 Harness 框架（接口、约束、决策）
### 4.3 LoopHarnessMediator
### 4.4 BudgetTracker / QuotaEnforcer
### 4.5 AuditEvent 与审计流水线
### 4.6 OpenClaw Gateway
### 4.7 ClawToolAdapter 与 ToolContract

## 5. 接口与数据契约
### 5.1 核心 Java 接口伪代码
### 5.2 OpenClaw 请求/响应 JSON Schema
### 5.3 SSE 事件扩展规范
### 5.4 AuditEvent 数据模型
### 5.5 关键时序图（Mermaid）

## 6. 与现有三种执行模式的整合
### 6.1 SIMPLE 模式改造
### 6.2 COMPLEX 模式改造
### 6.3 COLLABORATIVE 模式改造

## 7. 记忆层整合
### 7.1 四级记忆在 Loop/Harness 中的角色
### 7.2 经验回写与策略召回流程

## 8. 配置驱动与热更新
### 8.1 Loop/Harness 配置项设计
### 8.2 与 AiConfigHolder 的集成
### 8.3 动态策略加载与版本管理

## 9. 可观测性与告警
### 9.1 新增指标清单
### 9.2 审计日志与查询
### 9.3 告警规则扩展
### 9.4 前端管理面设计

## 10. 实施路线图
### 10.1 第一阶段：Harness 基础框架与 GuardRail/Checkpoint 重构
### 10.2 第二阶段：Loop Controller 与 SIMPLE/COMPLEX 模式嵌入
### 10.3 第三阶段：OpenClaw 协议网关与外部接入
### 10.4 第四阶段：外循环经验学习与策略自优化
### 10.5 各阶段验收标准

## 11. 风险与应对
### 11.1 技术风险
### 11.2 安全风险
### 11.3 性能风险
### 11.4 运维风险

## 12. 测试策略
### 12.1 单元测试
### 12.2 集成测试
### 12.3 混沌测试
### 12.4 压力与配额测试

## 13. 附录
### 13.1 术语表
### 13.2 参考文件索引
### 13.3 模块改造清单（表格）
```

---

## 8. 约束与假设

- 保持与现有 Spring Boot 3.4 + Spring AI 1.1.4 + Vue 3.5 技术栈一致。
- 新增后端代码需包含单元测试或集成测试（参考 `AGENTS.md` 规范）。
- 环境变量与凭据禁止硬编码。
- 优先复用现有模块：`SharedMemoryBus`、`AiConfigHolder`、`MetricsService`、`GuardRailService`、`CheckpointService`、`AlertNotificationService`。
- 中文注释/日志，英文类名/方法名/变量名。
- 设计方案需考虑向后兼容性，避免破坏现有 `/api/craft/**`、 `/api/v2/chat/**` 与 MCP 接口。
- 数据库表结构变更需给出迁移脚本思路。

---

## 9. 质量评价标准

请确保分析满足以下标准：

- [ ] 明确 Loop/Harness 在全系统各层的位置，而不是孤立地讨论 OpenClaw。
- [ ] 每个设计建议都映射到具体现有模块的改造或新增模块。
- [ ] 提供模块级影响矩阵，明确变更范围与兼容性风险。
- [ ] Loop 与 Harness 的边界清晰，协同机制有具体组件（如 Mediator）承载。
- [ ] OpenClaw 有清晰的协议契约、网关职责与接入流程。
- [ ] 提供可直接进入详细设计的接口伪代码、数据流图与状态机。
- [ ] 实施路线图分阶段、可验收、风险可控。
- [ ] 覆盖可观测性、安全性、测试、运维与前端管理面。
- [ ] 考虑配置驱动、热更新与向后兼容。

---

## 10. 参考文件索引

- `README.md` — 项目概述、架构图、API 说明
- `report/AgentCraft-Claw_Technical_Architecture_Report.md` — 完整技术架构报告
- `report/agentcraft-architecture-assessment.md` — 架构评估与演进建议
- `AGENTS.md` — 项目编码规范与修改注意事项
- `backend/src/main/java/com/simon/agentcraft/craft/CraftEngine.java`
- `backend/src/main/java/com/simon/agentcraft/craft/AutoPlanner.java`
- `backend/src/main/java/com/simon/agentcraft/swarm/SwarmOrchestrator.java`
- `backend/src/main/java/com/simon/agentcraft/swarm/DagScheduler.java`
- `backend/src/main/java/com/simon/agentcraft/agent/CraftEngine.java`
- `backend/src/main/java/com/simon/agentcraft/agent/SelfReflection.java`
- `backend/src/main/java/com/simon/agentcraft/agent/QueryRouter.java`
- `backend/src/main/java/com/simon/agentcraft/safety/GuardRailService.java`
- `backend/src/main/java/com/simon/agentcraft/reflection/CheckpointService.java`
- `backend/src/main/java/com/simon/agentcraft/memory/SharedMemoryBus.java`
- `backend/src/main/java/com/simon/agentcraft/mcp/McpToolsConfig.java`
- `backend/src/main/java/com/simon/agentcraft/claw/ClawRegistry.java`
- `backend/src/main/java/com/simon/agentcraft/config/AiConfigHolder.java`
- `backend/src/main/java/com/simon/agentcraft/metrics/MetricsService.java`
- `backend/src/main/java/com/simon/agentcraft/service/AlertNotificationService.java`
- `backend/src/main/java/com/simon/agentcraft/service/AuditService.java`
- `backend/src/main/java/com/simon/agentcraft/controller/AuditController.java`
- `backend/src/main/java/com/simon/agentcraft/openclaw/OpenClawController.java`
- `backend/src/main/java/com/simon/agentcraft/openclaw/OpenClawGateway.java`
- `backend/src/main/java/com/simon/agentcraft/openclaw/interop/AgentRegistryService.java`
- `backend/src/main/java/com/simon/agentcraft/openclaw/interop/AgentTaskDelegator.java`

---

> **提示**：本 Prompt 旨在生成一份可直接指导后续代码实现的全系统整合方案。请保持批判性思维：既要指出系统哪里可以做得更好，也要论证为什么这些改造能够提升整体功能性、可靠性、可观测性与可扩展性。避免泛泛而谈，每个结论尽量落到模块、接口、数据流或配置项。
