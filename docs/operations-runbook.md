# AgentCraft-Claw 生产运维 Runbook

> 本 Runbook 覆盖 AgentCraft-Claw 全栈部署后的健康检查、告警验证、日志查询、TechBlogHub 运维、备份恢复与故障排查。

## 1. 一键部署验证

```bash
# 启动全栈
docker compose up -d --build

# 查看所有服务状态（应为 healthy）
# 期望：backend / frontend / mysql / redis / minio / milvus / etcd / prometheus / grafana / loki / alertmanager
docker compose ps

# 查看后端启动日志
docker compose logs -f backend
```

## 2. 核心健康检查

```bash
# 后端健康
curl http://localhost/api/actuator/health

# Prometheus Targets（应包含 agentcraft-backend 且状态为 up）
curl http://localhost:9090/api/v1/targets | grep -o '"health":"up"' | wc -l

# Alertmanager 状态
curl http://localhost:9093/api/v2/status | python -m json.tool

# Grafana 登录（默认 admin/admin，生产必须修改）
curl -u admin:admin http://localhost:3000/api/org

# Loki 就绪
curl http://localhost:3100/ready
```

## 3. 告警测试

### 3.1 手动推送测试告警到后端

```bash
curl -X POST http://localhost/api/internal/alerts/webhook \
  -H "Content-Type: application/json" \
  -d '{
    "version": "4",
    "status": "firing",
    "alerts": [{
      "status": "firing",
      "labels": {"alertname": "AgentCraftTestAlert", "severity": "warning"},
      "annotations": {"summary": "测试告警", "description": "用于验证后端接收与前端展示"},
      "startsAt": "2024-01-01T00:00:00Z",
      "fingerprint": "test-fp-001"
    }]
  }'
```

### 3.2 触发 Prometheus 真实告警

在本地制造高 JVM 堆内存（谨慎操作）：

```bash
# 进入后端容器
docker exec -it agentcraft-backend sh

# 使用 jmap 或向 /actuator/prometheus 发送大量请求触发阈值
```

更安全的做法是临时调低告警阈值：编辑 `infra/prometheus/alerts.yml`，将 `AgentCraftHighJvmHeapUsage` 阈值从 0.85 改为 0.01，然后重载 Prometheus：

```bash
curl -X POST http://localhost:9090/-/reload
curl -X POST http://localhost:9093/-/reload
```

### 3.3 验证真实通知通道

```bash
# 钉钉
curl -X POST http://localhost/api/internal/alerts/notify/dingtalk \
  -H "Content-Type: application/json" \
  -d '{"version":"4","status":"firing","alerts":[{"status":"firing","labels":{"alertname":"Test","severity":"critical"},"annotations":{"summary":"钉钉测试","description":"测试"},"startsAt":"2024-01-01T00:00:00Z"}]}'

# 飞书
curl -X POST http://localhost/api/internal/alerts/notify/feishu \
  -H "Content-Type: application/json" \
  -d '{"version":"4","status":"firing","alerts":[{"status":"firing","labels":{"alertname":"Test","severity":"warning"},"annotations":{"summary":"飞书测试","description":"测试"},"startsAt":"2024-01-01T00:00:00Z"}]}'

# 企业微信
curl -X POST http://localhost/api/internal/alerts/notify/wechat_work \
  -H "Content-Type: application/json" \
  -d '{"version":"4","status":"firing","alerts":[{"status":"firing","labels":{"alertname":"Test","severity":"warning"},"annotations":{"summary":"企业微信测试","description":"测试"},"startsAt":"2024-01-01T00:00:00Z"}]}'

# 短信
curl -X POST http://localhost/api/internal/alerts/notify/sms \
  -H "Content-Type: application/json" \
  -d '{"version":"4","status":"firing","alerts":[{"status":"firing","labels":{"alertname":"Test","severity":"critical"},"annotations":{"summary":"短信测试","description":"测试"},"startsAt":"2024-01-01T00:00:00Z"}]}'
```

### 3.4 Alertmanager 配置校验

修改 `infra/alertmanager/alertmanager.yml` 后，必须校验语法：

```bash
docker run --rm -v $(pwd)/infra/alertmanager/alertmanager.yml:/etc/alertmanager/alertmanager.yml \
  prom/alertmanager:v0.27.0 amtool check-config /etc/alertmanager/alertmanager.yml
```

校验通过后重载：

```bash
curl -X POST http://localhost:9093/-/reload
```

## 4. 日志查询

### 4.1 容器日志

```bash
# 后端最近 100 行
docker compose logs --tail=100 backend

# 实时日志
docker compose logs -f backend

# 按服务过滤
docker compose logs -f alertmanager
```

### 4.2 Loki 查询示例

在 Grafana Explore 中输入 LogQL：

```logql
{app="agentcraft-claw"}
```

按级别过滤：

```logql
{app="agentcraft-claw"} |= "ERROR"
```

按类过滤：

```logql
{app="agentcraft-claw"} |= "SwarmOrchestrator"
```

## 5. TechBlogHub 运维

### 5.1 查看抓取任务状态

```bash
# 后端日志实时查看 TechBlogHub 抓取进度
docker compose logs -f backend | grep -i techblog

# 数据库查看最近抓取任务
mysql -u root -p${MYSQL_ROOT_PASSWORD} -h localhost -P 3307 agentcraft -e \
  "SELECT id, source_id, status, title_zh, created_at FROM tech_blog_article ORDER BY created_at DESC LIMIT 20;"
```

### 5.2 手动触发博客抓取

```bash
curl -X POST http://localhost/api/v2/tech-blog/crawl \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer {jwt}" \
  -d '{"query":"帮我抓 Anthropic 近期 5 篇","sources":["anthropic"],"maxArticles":5,"autoTranslate":true}'
```

### 5.3 生成并下载离线站点

```bash
# 生成站点
curl -X POST http://localhost/api/v2/tech-blog/export \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer {jwt}" \
  -d '{"name":"Anthropic-Agent-专题","filters":{"sources":["anthropic"],"tags":["Agent"]}}'

# 使用返回的 exportId 下载（会 302 到 MinIO 预签名 URL）
curl -L -H "Authorization: Bearer {jwt}" \
  http://localhost/api/v2/tech-blog/export/{exportId}/download \
  -o tech-blog-site.zip
```

### 5.4 TechBlogHub 常见问题

#### 目标网站 403 / 反爬拦截

1. 增加请求间隔：`TECH_BLOG_REQUEST_INTERVAL_MS` ≥ 3000
2. 开启 Playwright 动态渲染：`TECH_BLOG_PLAYWRIGHT_ENABLED=true`，并确保容器/宿主机已安装浏览器二进制
3. 检查目标域名是否在 `application.yml` `tech-blog.url-whitelist` 中
4. 查看 `techblog.fetch.failed` 指标标签中的失败原因

#### Reviewer 评分持续不达标

1. 检查 `tech_blog.reviewer.threshold` 是否过高（默认 0.85）
2. 查看单篇文章 `fail_reason` 与四维分数
3. 调整 `backend/src/main/resources/prompts/` 下的翻译/摘要提示词模板

---

## 6. 测试与回归

### 6.1 后端测试

```bash
cd backend

# 全量测试
mvn test

# 仅集成测试
mvn test -Dtest='*IntegrationTest'

# 全量打包（含测试）
mvn clean package
```

> Spring Boot 3.4 已弃用 `@MockBean`，项目统一使用 `@MockitoBean`。

### 6.2 前端测试

```bash
cd frontend

# 类型检查
npm run type-check

# 构建
npm run build

# ESLint 检查
npm run lint

# Prettier 格式化
npm run format
```

### 6.3 Windows 本地测试异常

若 Windows 本地 JAVA_HOME 或 Maven 版本异常，可使用 Docker 测试镜像：

```bash
cd backend
MSYS_NO_PATHCONV=1 docker run --rm -v "$(pwd -W)":/app -w /app agentcraft-backend:builder mvn test -Dspring.profiles.active=test
```

---

## 7. 常见故障排查

### 7.1 后端无法启动

```bash
# 检查 JWT_SECRET 是否设置
docker compose exec backend env | grep JWT_SECRET

# 检查数据库连接
docker compose exec backend wget -qO- http://localhost:8080/actuator/health

# 检查 MySQL 初始化是否成功
docker compose logs mysql | tail -50
```

### 7.2 Alertmanager 配置报错

```bash
# 检查配置语法
docker run --rm -v $(pwd)/infra/alertmanager/alertmanager.yml:/etc/alertmanager/alertmanager.yml \
  prom/alertmanager:v0.27.0 amtool check-config /etc/alertmanager/alertmanager.yml

# 查看 Alertmanager 日志
docker compose logs alertmanager
```

### 7.3 Prometheus 抓取失败

```bash
# 检查后端 /actuator/prometheus 是否可访问
curl http://localhost/api/actuator/prometheus | head

# 检查 Prometheus 配置
curl http://localhost:9090/api/v1/targets
```

### 7.4 前端无法访问

```bash
# 检查前端是否依赖后端健康检查
docker compose ps frontend

# 检查 Nginx 日志
docker compose logs frontend

# 检查后端 API 是否可达
curl http://localhost/api/actuator/health
```

### 7.5 Milvus 连接失败

```bash
# 检查 Milvus 是否健康
curl http://localhost:19530/healthz

# 检查后端日志中的 Milvus 连接错误
docker compose logs backend | grep -i milvus
```

## 8. 日常维护

### 8.1 清理旧数据

```bash
# 停止并清理所有数据（开发环境）
docker compose down -v

# 仅清理 Prometheus 数据
docker volume rm agentcraft_agentcraft_prometheus_data

# 仅清理 Loki 数据
docker volume rm agentcraft_agentcraft_loki_data
```

### 8.2 更新部署

```bash
# 拉取最新代码后重新构建
git pull
docker compose up -d --build
```

### 8.3 备份

```bash
# 备份 MySQL
docker exec agentcraft-mysql mysqldump -u root -p${MYSQL_ROOT_PASSWORD} agentcraft > agentcraft_backup.sql

# 备份 MinIO（包含文档与 TechBlogHub 离线站点）
docker exec agentcraft-minio mc mirror local/agentcraft /backup/agentcraft
docker exec agentcraft-minio mc mirror local/tech-blog-sites /backup/tech-blog-sites
```

### 8.4 日志保留策略

- Loki 默认使用镜像内置配置，索引保留 24h，chunk 保留 7d；生产部署建议通过自定义 `loki-config.yaml` 调整保留周期。
- Prometheus TSDB 默认保留 15d，可通过 `--storage.tsdb.retention.time` 调整。
- 后端应用日志通过 Loki 聚合，容器本地日志可通过 `docker compose logs` 查看。

## 9. 桌面应用运维

针对使用 `desktop/` 下 Electron 桌面控制台部署的场景。

### 9.1 安装包生成与分发

```bash
cd desktop
npm install
npm run dist
# 产物位于 desktop/dist/AgentCraft-Claw Setup.exe
```

### 9.2 首次启动配置

桌面应用安装完成后的逐步配置（含环境变量填写、服务启动、账号登录与首次对话）请参考 [docs/getting-started.md](./getting-started.md) 的「路径 B：桌面应用安装后的配置」。

简版步骤：

1. 安装并运行 Docker Desktop。
2. 打开 AgentCraft-Claw 桌面应用。
3. 在「环境配置」中填写必填项：
   - `BAILIAN_API_KEY`
   - `JWT_SECRET`（可点击生成）
   - `MYSQL_ROOT_PASSWORD`
4. 点击「启动」，等待服务全部运行后点击「打开前端」。
5. 使用 `AGENTCRAFT_ADMIN_USERNAME` / `AGENTCRAFT_ADMIN_PASSWORD` 登录（密码留空时见后端首次启动日志），按 [docs/getting-started.md](./getting-started.md) 完成 AI Key 与知识库配置。

> ⚠️ **安全提醒**：系统不含任何默认账号。`.env` 中的 `JWT_SECRET`、`ALERT_WEBHOOK_TOKEN`、`METRICS_TOKEN`、`OPENCLAW_HMAC_SECRET` 必须是随机生成的独立值。

### 9.3 常见问题排查

| 现象 | 排查步骤 |
|---|---|
| 提示「未检测到 Docker」 | 确认 Docker Desktop 正在运行；Windows 用户检查系统托盘是否有 Docker 图标。 |
| 启动后服务状态不刷新 | 点击「刷新」按钮；如仍无数据，检查 PowerShell / CMD 是否能执行 `docker compose ps`。 |
| 端口冲突 | 常见冲突端口：`80`（nginx）、`8080`（backend）、`3307`（MySQL）、`6380`（Redis）。在「环境配置」中修改对应端口映射，或停止占用端口的程序。 |
| 前端无法打开 | 确认 `frontend` 容器已 running；日志面板搜索 `nginx` 或 `backend` 相关错误。 |
| 日志不滚动 | 日志通过 IPC 推送，若 compose 命令被阻塞，尝试「停止」后重新「启动」。 |

### 9.4 升级桌面应用

1. 下载新版安装包并覆盖安装。
2. 新版安装包会更新 `docker-compose.yml`、前后端构建上下文。
3. 启动后桌面应用会自动执行 `docker compose up -d --build`，按需重建镜像。
4. 用户已有的 `.env` 文件不会被覆盖；若新增必填变量，首次启动会提示补充。

### 9.5 数据目录

桌面应用本身不保存业务数据；所有持久化数据均由 Docker Compose 卷管理：

- `agentcraft_mysql_data`
- `agentcraft_redis_data`
- `agentcraft_minio_data`
- `agentcraft_milvus_data`

需要彻底重置数据时，在桌面应用中先「停止」服务，然后打开 PowerShell 执行：

```powershell
docker compose down -v
```

> ⚠️ 此操作会清空所有业务数据，请提前备份。
