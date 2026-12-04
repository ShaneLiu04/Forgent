# 后端测试策略

## 测试分层

| 类型 | 位置 | 说明 |
|------|------|------|
| 单元测试 | `src/test/java/.../service/`、`.../metrics/`、`.../safety/`、`.../harness/`、`.../loop/`、`.../techblog/tool/` | 不依赖 Spring 容器，直接实例化被测类并注入 Mockito mock。 |
| 集成测试 | `src/test/java/.../integration/`、`.../techblog/integration/` | 使用 `@SpringBootTest` + H2 内存库 + MockMvc + `@MockitoBean`，验证 Controller、JWT、RAG 流水线、TechBlogHub 等完整链路。 |
| 组件测试 | `src/test/java/.../swarm/`、`.../llm/resilience/` | 针对 `DagScheduler`、`SwarmOrchestrator`、`ResilientChatModel` 等核心编排与韧性组件，使用 stub ChatModel 与 mock MemoryBus。 |

## profile 说明

集成测试统一使用 `test` profile，对应 `src/test/resources/application-test.yml`：

- 数据库：H2 内存库（MySQL 兼容模式），表结构由 `src/test/resources/schema.sql` 初始化。
- Redis：配置为 localhost，但 RedisAutoConfiguration 在缺少连接时仍可能启动；如测试报错可添加 `@TestConfiguration` 替换 `StringRedisTemplate` 为 mock。
- LLM：`spring.ai.openai.api-key` 固定为测试值，真实 ChatModel bean 会被 `@MockitoBean` 覆盖。
- Loki：测试 profile 下关闭日志推送，避免产生网络请求。
- 告警通道：默认全部关闭，避免测试时触发真实 webhook。

## 运行测试

```bash
cd backend
mvn test
```

单独运行集成测试：

```bash
mvn test -Dtest='*IntegrationTest'
```

Windows 本地若 JAVA_HOME 异常，可使用 Docker 测试镜像：

```bash
cd backend
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W)":/app -w /app agentcraft-backend:builder mvn test -Dspring.profiles.active=test
```

## Mock 策略

- **JWT 测试**：使用 `JdbcTemplate` 在 H2 中写入测试用户，`PasswordEncoder` 真实加密。
- **Controller 测试**：使用 `MockMvc` + `@MockitoBean` 服务层，验证安全白名单、角色权限、参数校验。
- **RAG 测试**：`@MockitoBean` 所有检索组件与 `ChatModel`，验证 `RagPipeline.execute()` 调用顺序。
- **Swarm 测试**：mock `AiConfigHolder.getChatModel()` 返回 stub `ChatModel`，验证 DAG 分层与并行执行。
- **Loop / Harness 测试**：mock `Loop`/`Harness` 实现，验证 `LoopEngine`/`HarnessEngine` 的优先级编排与决策冲突处理。
- **TechBlogHub 测试**：mock `ContentFetchTool`/`TechBlogReviewer`，验证抓取 → 翻译 → 摘要 → 标签 → Review → 入库链路。
