# Forgent 代码检视与质量加固报告

日期：2026-12-05

## 1. 检视范围与方法

- 代码规模：938 个受版本控制文件；Java 636 个、Vue 54 个、TypeScript 50 个、Python 25 个。
- 本地 skill：`code-review`、`huawei-java-standards`、`it-web-security-review`。
- 自动扫描：Semgrep `p/java`、`p/javascript`、`p/python`、`p/secrets`，覆盖 753 个文件、322 条规则。
- 构建验证：Maven 测试、前端 `vue-tsc` + Vite build、桌面端 `vue-tsc` + electron-vite build。
- 人工重点：认证与授权、WebSocket、文件上传/解析、SSRF、RAG 数据链路、Python 服务、Electron、Nginx、PWA。

## 2. 已修复的高风险问题

### 认证、授权与会话

- **Yjs 协作 WebSocket 未认证**：原先允许任意 Origin，并信任消息体里的 `userId`/`kbId`。新增握手拦截器，使用登录 Cookie/Authorization 校验 JWT、校验 Origin、吊销状态、账号状态和知识库存在性；消息只使用握手阶段写入的可信身份。
- **租户 Header 可伪造**：`X-Tenant-Id` 原先优先于 JWT 且默认信任。新增 `agentcraft.tenant.allow-header`，默认关闭；仅在可信网关剥离/重写该 Header 时开启。
- **MCP/统计/切片接口越权**：`/api/mcp/**`、`/api/v2/stats/**`、`/api/kb/chunks/**` 仅要求登录，普通用户可访问管理数据。已加类级 `@PreAuthorize("hasRole('ADMIN')")`。
- **登录暴力破解**：新增 Redis 双维度失败计数（用户名 + 来源 IP），超过阈值短期锁定；登录失败写入登录日志。
- **SSO 用户密码明文落库**：OAuth2 自动创建用户时使用 UUID 明文作为密码，已改为 BCrypt；OAuth2 成功响应不再把 JWT 返回给前端脚本，仅写 HttpOnly Cookie。
- **敏感字段 `toString` 泄露**：`SysUser.password`、登录/注册/改密/重置 DTO 密码、`LoginVO.token`、API Key 明文、AI 配置值、SSO 密钥均加 `@ToString.Exclude`。
- **PII 日志**：手机号/邮箱绑定日志改为掩码；Craft 反馈不再记录完整评论。

### 文件、网络与 SSRF

- **MinIO Bucket 整桶公开读**：原策略允许匿名读取 `knowledge/` 文档。改为仅公开 `avatar/*`，知识库文件继续使用短期预签名 URL。
- **文档解析无界读取**：`DocumentExtractor` 先 `readAllBytes` 再检查 100MB，恶意大文件会先耗尽内存；改为边读边限流。
- **OCR/输入资源耗尽**：Python OCR 增加 10MB 上传上限、Pillow 像素上限与解压炸弹异常处理；Embedding/Rerank/Safety 增加批次与字符上限。
- **SSRF 重定向绕过**：新增不跟随重定向的 `safeRestTemplate`，用于 OpenClaw 回调、Agent 互联和连通性测试；WebBridge 对每次导航（含 30x）重新做域名/IP 白名单校验；`SafeUrlValidator` 补充 TEST-NET、6to4、Teredo、IPv6 文档地址等保留段。
- **WebSocket 代理缺失**：Nginx 增加 `/ws/` 与 `/api/speech/ws` 的 Upgrade 代理；补充 `client_max_body_size 100m`，否则知识库大文件上传会被 Nginx 默认 1MB 拒绝。

### 稳定性与数据一致性

- **Yjs 协作房间泄漏**：空房间移除时未取消定时持久化任务；改为房间级 `ScheduledFuture`，空房间/停机时取消。Yjs 状态由无界更新列表改为只保留最新快照。
- **OpenClaw 回调/任务泄漏**：回调注册在完成/超时/异常/拦截后清理；异步回调改用有界 `callbackExecutor`；Agent 异步任务增加 10 分钟超时与清理。
- **分页与消息大小**：会话、消息、知识库、切片、用户、登录日志等接口限制每页上限；聊天/Craft 输入限制 8000 字符、KB 数量 50；Yjs 单消息 1MB、单次更新 512KB。
- **Electron JWT 密钥**：`Math.random()` 改为 `crypto.randomBytes(48)`；`.env` 写入增加键名/换行校验；Docker 子进程增加 `error` 事件处理。
- **静态站点 XSS**：离线 TechBlog 站点的 Markdown 链接/图片与原文链接增加协议白名单；标题、日期、阅读时长统一转义。
- **PWA 隐私**：移除 `/api/` 的运行时缓存，避免用户信息、会话和知识库内容残留在 Cache Storage。

### 其他修复

- Speech WebSocket 的错误响应改为 JSON 序列化，消除字符串拼接导致的 JSON 注入；限制单帧音频 2MB。
- OAuth2 Cookie 显式 `SameSite=Lax`；LDAP/SSO 角色统一小写并指定 `Locale.ROOT`。
- 用户状态/角色白名单校验；用户偏好 16KB 上限；知识库名称/分类/描述/版本标签长度校验。
- `McpConsoleController`、`StatsController`、`KbChunkController` 管理员授权；分页上限统一。
- Nginx 增加基础安全响应头；Vite 增加 `/ws` 开发代理。

## 3. 验证结果

- 后端：`mvn test` 通过（431 项测试，0 失败）。
- 前端：`npm run type-check`、`npm run build-only` 通过。
- 桌面端：`npm run type-check`、`npm run build` 通过。
- Semgrep：0 个未处理的高置信度 finding（原 MD5 缓存键已改 SHA-256）。
- 全树扫描：无第三方代码托管平台的镜像或引用内容。

## 4. 残余风险与后续建议

- `agentcraft` 仍作为 Java 包名、数据库名、容器名等兼容标识保留；对外品牌与仓库名为 Forgent。
- 多租户 JWT 中尚未携带 `tenant_id`；当前默认关闭 Header 信任，启用多租户前需要补齐租户绑定链路。
- Speech WebSocket 仍兼容 query token；由于端点同时受 Spring Security 保护，建议后续改为握手阶段读取 Cookie/Header。
- npm 审计仍存在依赖链漏洞（主要集中在开发/构建依赖）；升级需要单独做兼容性回归，本次未强行升级。
- 插件系统仍是 JVM 内任意代码执行模型，默认关闭且要求 SHA-256 白名单；生产环境应保持该默认值。
