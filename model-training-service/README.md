# AgentCraft-Claw 模型训练服务

## 概述

独立的 Python FastAPI 服务，负责 AgentCraft-Claw 各角色（Planner / Reviewer / Safety）的 LoRA 微调训练、PPO 强化学习训练，以及训练完成后向 vLLM 部署 LoRA 适配器。

## 架构

- **FastAPI** 提供 HTTP REST API 接收训练任务
- **BackgroundTasks** 异步执行训练，避免阻塞主线程
- **LLaMA-Factory** 封装（优先 CLI，降级 transformers + PEFT）
- **PPOTrainer** 本地轻量实现，支持 Agent 轨迹强化学习
- **DataPreprocessor** 统一数据格式转换（Alpaca / ShareGPT）

## 支持的训练任务

| 端点 | 角色 | 基座模型 | LoRA 配置 |
|------|------|----------|-----------|
| `POST /api/v1/training/planner` | Planner | Qwen2.5-7B | rank=64, alpha=128 |
| `POST /api/v1/training/reviewer` | Reviewer | Qwen2.5-3B | rank=32, alpha=64 |
| `POST /api/v1/training/safety` | Safety | Qwen2.5-3B | rank=32, alpha=64 |
| `POST /api/v1/training/ppo` | PPO 强化学习 | 任意 | 不适用 |

## 部署

```bash
# 本地开发
cd model-training-service
pip install -r requirements.txt
uvicorn app.main:app --reload --port 8080

# Docker 构建
docker build -t agentcraft-model-training .

# Docker Compose（由项目根目录 docker-compose.yml 统一管理）
docker compose up -d model-training-service
```

## 环境变量

复制 `.env.example` 为 `.env` 并修改：

```bash
cp .env.example .env
```

关键变量：
- `VLLM_PLANNER_URL` / `VLLM_REVIEWER_URL` — vLLM 服务地址
- `MODELS_DIR` / `LORA_DIR` — Docker 卷挂载路径（与 vLLM 共享）
- `PLANNER_LORA_RANK` / `REVIEWER_LORA_RANK` — LoRA 超参数

## API 文档

启动服务后访问：
- Swagger UI: http://localhost:8080/docs
- ReDoc: http://localhost:8080/redoc

## 目录说明

```
app/
├── main.py                  # FastAPI 入口
├── config.py                # 环境配置
├── api/
│   └── training_api.py      # REST API 路由
├── training/
│   ├── llama_factory.py     # LLaMA-Factory 训练封装
│   ├── ppo_trainer.py       # PPO 强化学习训练
│   └── data_preprocessor.py # 数据预处理
└── models/                  # 模型缓存目录（Docker 卷）
```
