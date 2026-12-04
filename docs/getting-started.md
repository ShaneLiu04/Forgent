# AgentCraft-Claw 首次使用配置指南

> 本指南站在**最终用户**视角，帮助你进入 AgentCraft-Claw 系统后，在 5 分钟内完成必要配置，并体验到第一次基于知识库检索（RAG）的智能问答。
>
> 如果你还没完成部署或安装，请先参考：
> - [Docker 一键部署](../README.md#快速开始)
> - [桌面应用安装](../desktop/README.md)

---

## 0. 进入系统

### 路径 A：通过 Docker 部署

在浏览器地址栏输入：

```
http://localhost
```

### 路径 B：通过桌面应用

打开 AgentCraft-Claw 桌面应用，完成环境配置并点击「启动」，待服务状态均为「运行中」后，点击「打开前端」。系统浏览器会自动访问 `http://localhost`。

---

## 1. 首次登录

### 1.1 初始化管理员账号

系统**不再预置任何默认账号或默认密码**。后端首次启动时，如果数据库中没有管理员，会自动创建一个：

| 配置项 | 说明 |
|---|---|
| `AGENTCRAFT_ADMIN_USERNAME` | 管理员用户名，默认 `admin` |
| `AGENTCRAFT_ADMIN_PASSWORD` | 管理员密码，至少 12 位；留空则生成 20 位随机密码，并在后端启动日志中**只打印一次** |

留空时可通过 `docker compose logs backend | grep -A3 "初始管理员"` 查看生成的密码。登录后请立即修改密码。普通用户通过注册页自行注册。

### 1.2 登录后界面

登录成功后默认进入 **Chat** 页面。左侧菜单根据角色不同显示不同入口：

- **管理员可见**：Chat、Command Center、Knowledge（知识库）、MCP、Dashboard、AI Config、Alerts、RAG Eval、A/B Test、Audit、Trace、Tech Blog
- **普通用户可见**：Chat、Command Center、Profile

首次进入系统时，虽然可以直接聊天，但此时还没有配置知识库和确认 AI Key，回答将基于通用知识，无法体现 AgentCraft-Claw 的 RAG 能力。

---

## 2. 配置 AI Provider（管理员必须操作）

要让 Chat 真正调用大模型，首先需要确保百炼 API Key 已配置。

### 2.1 进入 AI 配置中心

1. 使用 `admin` 账号登录。
2. 点击左侧菜单 **AI Config**（AI 配置中心）。
3. 选择分组 **基础连接**（Connection）。

### 2.2 填写 API Key

找到 `BAILIAN_API_KEY`，填入从 [阿里云百炼控制台](https://bailian.console.aliyun.com/) 获取的 API Key。

> 如果你已经在 `.env` 中填写了 `BAILIAN_API_KEY` 并重启了服务，这里会显示已配置的值，只需确认无误即可。

### 2.3 确认默认模型（通常无需修改）

| 配置项 | 默认值 | 说明 |
|---|---|---|
| `llm.model` | `qwen-plus` | 对话模型 |
| `llm.embedding_model` | `text-embedding-v3` | 向量模型，1024 维 |
| `llm.base_url` | `https://dashscope.aliyuncs.com/compatible-mode` | 百炼兼容模式端点 |

如果只是在标准场景下使用，保持默认即可。点击「保存」或「保存全部」，右上角会提示保存成功。

> 💡 AI 配置中心支持**热更新**，保存后立即生效，无需重启后端。

---

## 3. 创建知识库并上传文档（管理员必须操作）

RAG 的核心是「把文档变成可检索的知识」。你需要先创建一个知识库并上传文档。

### 3.1 进入知识库页面

1. 点击左侧菜单 **Knowledge**（知识库）。
2. 如果当前没有任何知识库，页面会显示空状态提示。

### 3.2 上传文档

1. 点击上传按钮，选择本地文件：支持 **PDF、DOCX、TXT、MD**。
2. 填写 **Category**（分类，必填），例如 `产品手册`、`技术规范`、`会议纪要`。
3. 可选填写 Description（描述）。
4. 点击确认上传。

### 3.3 等待文档处理完成

上传后文档会进入解析、分片、向量化流程。在知识库列表中观察状态：

- `processing`：正在处理
- `ready`：已完成，可被检索
- `failed`：处理失败，可查看日志或重新上传

> 首次上传可能需要 30 秒到数分钟，取决于文档大小和机器性能。

---

## 4. 开始第一次 RAG 对话

### 4.1 返回 Chat 页面

点击左侧菜单 **Chat**。

### 4.2 选择知识库

在 Chat 页面顶部的下拉框中：

- 选择你刚刚创建的知识库；或
- 不选择任何知识库，系统会自动检索所有状态为 `ready` 的知识库。

### 4.3 发送问题

在输入框中发送一个与文档内容相关的问题，例如：

> 「这份文档主要讲了什么？」
> 「文档中提到的核心流程是什么？」
> 「请总结一下第三章的内容。」

### 4.4 观察 RAG 效果

如果配置正确，你会看到：

- 答案下方出现**来源引用**（文档名、页码/章节）。
- 答案基于你上传的文档内容，而不是泛泛而谈。

如果知识库中没有匹配内容，系统会提示：

> 「当前知识库中未找到与您问题高度相关的参考内容，以上回答基于通用知识，仅供参考。」

这通常意味着：
- 文档还在 `processing`，尚未 `ready`。
- 问题与文档内容差异较大，可尝试换一个问题。
- 知识库未被选中。

---

## 5. 常用后续配置（可选）

完成首次对话后，你可以继续探索以下配置：

### 5.1 修改默认密码

1. 点击右上角头像 → **Profile**（个人中心）。
2. 进入 **Security**（安全）标签页。
3. 修改当前登录密码。

### 5.2 创建普通用户

管理员进入 **Users**（用户管理），点击新增用户，分配 `user` 角色。普通用户登录后无需任何配置即可使用 Chat。

### 5.3 开启联网搜索

1. 进入 **AI Config** → **Web Search**。
2. 开启 `web_search.enabled`。
3. 填写 `TAVILY_API_KEY`（从 [Tavily](https://tavily.com/) 获取）。
4. 保存后，系统在知识库检索不足时会自动补充网络搜索结果。

### 5.4 调整 RAG 参数

在 **AI Config** → **RAG** 中可调整：

- `rag.vector_top_k`：向量检索返回数量
- `rag.bm25_top_k`：关键词检索返回数量
- `rag.rerank_top_k`：重排后最终参与生成的片段数

### 5.5 配置 MCP 工具

进入 **MCP** 页面，可注册、启用或停用 MCP Server 暴露的工具，供 Agent 在任务执行中调用。

---

## 常见问题

### Q1：管理员登录失败

- 确认后端服务已正常启动：`curl http://localhost/api/actuator/health` 应返回 `{"status":"UP"}`。
- 确认 `JWT_SECRET` 已正确配置且长度 ≥ 32 字节。
- 确认使用的是 `AGENTCRAFT_ADMIN_PASSWORD`，或首次启动日志里打印的随机密码。
- 管理员只会在“库中没有管理员”时创建一次；忘记密码需由数据库管理员重置 `sys_user` 中的 BCrypt 哈希。

### Q2：AI Config 保存后 Chat 仍提示模型调用失败

- 确认 `BAILIAN_API_KEY` 有效且未过期。
- 确认阿里云百炼账户有余额。
- 查看后端日志中是否有 `Bailian` 或 `ChatModel` 相关错误。

### Q3：知识库状态一直显示 processing

- 检查 `backend` 容器日志：`docker compose logs -f backend`。
- 常见原因：Milvus 未就绪、MinIO 不可达、文档解析异常。
- 可尝试重新上传或更换文档格式（推荐先用 TXT 或 MD 测试）。

### Q4：回答没有来源引用

- 确认知识库状态为 `ready`。
- 确认 Chat 页面顶部已选择目标知识库。
- 尝试提问与文档内容更相关的问题。

### Q5：普通用户看不到 Knowledge / AI Config 菜单

这些菜单仅对 `admin` 角色可见。如需为某用户赋权，管理员可在 MySQL 中执行：

```sql
USE agentcraft;
UPDATE sys_user SET role = 'admin' WHERE username = '目标用户名';
```

然后让用户重新登录。
