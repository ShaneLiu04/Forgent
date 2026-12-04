# AgentCraft-Claw 桌面应用

基于 Electron 的 Windows 桌面控制台，用于一键本地启动、停止和监控 AgentCraft-Claw 全栈服务。

## 前置条件

- Windows 10/11 x64
- [Docker Desktop](https://www.docker.com/products/docker-desktop/) 已安装并正在运行
- Node.js 20+ 与 npm（仅开发/构建需要）

## 首次使用配置向导

### 阶段一：启动本地服务（桌面应用负责）

1. **确认 Docker Desktop 已启动**  
   检查系统托盘是否有 Docker 图标，且状态为「正在运行」。若未安装，应用会提示下载链接。

2. **打开 AgentCraft-Claw 桌面应用**  
   双击桌面快捷方式或开始菜单中的 **AgentCraft-Claw** 图标。

3. **填写环境变量**  
   首次启动会自动弹出「环境配置」窗口，填写以下必填项：

   | 字段 | 填写方式 |
   |---|---|
   | `BAILIAN_API_KEY` | 粘贴从 [阿里云百炼控制台](https://bailian.console.aliyun.com/) 复制的 API Key |
   | `JWT_SECRET` | 点击输入框右侧「生成」按钮自动生成 |
   | `MYSQL_ROOT_PASSWORD` | 自定义密码，开发环境可保留默认值 |

4. **保存并启动服务**  
   点击「保存并应用」后返回主界面，再点击右上角「启动」。首次启动会在线拉取 Docker 镜像并构建前后端，耗时约 3-5 分钟。

5. **打开前端**  
   当日志面板出现 `Started AgentCraftApplication`，且服务卡片均显示「运行中」后，点击「打开前端」按钮。系统浏览器将访问 `http://localhost`。

### 阶段二：进入系统后的软件配置（用户视角）

打开前端后，请按 [docs/getting-started.md](../docs/getting-started.md) 完成首次使用配置：

1. **登录**：使用环境配置中填写的 `AGENTCRAFT_ADMIN_PASSWORD` 登录管理员账号（留空时随机生成，见后端启动日志）。
2. **配置 AI Provider**：进入「AI Config → 基础连接」，确认/填写 `BAILIAN_API_KEY`。
3. **上传知识库**：进入「Knowledge」，上传至少一个 PDF / DOCX / TXT / MD 文档，等待状态变为 `ready`。
4. **开始对话**：返回「Chat」，选择知识库后提问，体验 RAG 检索问答。

> ⚠️ 系统不含默认密码；首次登录后请修改密码。

## 开发调试

```bash
cd desktop
npm install
npm run dev
```

开发模式下，桌面窗口会加载本地 Vite 渲染进程，并通过 `docker compose` 调用项目根目录的 `docker-compose.yml`。

## 构建安装包

```bash
cd desktop
npm run dist
```

输出目录为 `desktop/dist/`，包含 Windows NSIS 安装程序 `AgentCraft-Claw Setup 0.0.1.exe`。

## 打包说明

- 应用通过 `electron-builder` 打包，安装包内含项目根目录的 `docker-compose.yml`、`.env.example`、后端与前端构建上下文。
- 首次启动前请通过「环境配置」填写 `.env` 必填项：`BAILIAN_API_KEY`、`JWT_SECRET`、`MYSQL_ROOT_PASSWORD`。
- Docker 镜像在首次启动时在线拉取，无需预先下载。

## 常见问题

1. **提示「未检测到 Docker」**  
   请安装 Docker Desktop 并确保系统托盘图标显示 Docker 正在运行。

2. **端口被占用**  
   若 `80`、`8080`、`3307` 等端口被占用，可在「环境配置」中覆盖对应映射，或停止占用端口的程序。

3. **启动后前端无法访问**  
   点击「打开前端」将调用系统浏览器访问 `http://localhost`。若服务仍在启动中，请等待日志显示 `Started AgentCraftApplication` 后再试。

4. **登录后 Chat 无响应**  
   按 [docs/getting-started.md](../docs/getting-started.md) 检查 AI Key 是否已配置、知识库是否已 ready。
