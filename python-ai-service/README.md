# Python AI Service

AgentCraft-Claw 的 Python AI 子服务，提供 Embedding、Rerank、OCR、安全审查能力。

## 能力概览

| 服务 | 技术栈 | 说明 |
|------|--------|------|
| Embedding | sentence-transformers | `all-MiniLM-L6-v2` 或 `bge-large-zh`，支持 GPU 加速 |
| Rerank | cross-encoder | `ms-marco-MiniLM-L-6-v2` 或 `bge-reranker-large`，支持 GPU 加速 |
| OCR | EasyOCR | 支持中文、英文、日文，支持 GPU 加速 |
| Safety | transformers | 文本分类安全审查，含降级模式 |

## 启动方式

### 本地开发

```bash
pip install -r requirements.txt
python -m app.main
```

### Docker 部署

```bash
docker build -t agentcraft-ai-service .
docker run -p 50051:50051 -p 8080:8080 agentcraft-ai-service
```

## 服务端口

| 协议 | 端口 | 说明 |
|------|------|------|
| gRPC | 50051 | 高性能 RPC 服务 |
| HTTP | 8080 | FastAPI + 自动文档 |

## API 文档

启动后访问：http://localhost:8080/docs

## 环境变量

参考 `.env.example` 文件进行配置。

## 健康检查

- HTTP: `GET /health`
- gRPC: `HealthCheck` RPC
- Prometheus: `GET /metrics`
