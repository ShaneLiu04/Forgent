"""AgentCraft-Claw 模型训练服务配置管理"""
import os
from pathlib import Path
from typing import Optional

from pydantic_settings import BaseSettings


class Settings(BaseSettings):
    """全局配置，优先从环境变量读取，其次使用默认值"""

    # 服务基础配置
    APP_NAME: str = "AgentCraft-Claw Model Training Service"
    APP_VERSION: str = "1.0.0"
    APP_PORT: int = 8080
    LOG_LEVEL: str = "INFO"

    # vLLM 服务地址
    VLLM_PLANNER_URL: str = "http://vllm-planner:8000"
    VLLM_REVIEWER_URL: str = "http://vllm-reviewer:8001"

    # 模型与 LoRA 目录（Docker 卷挂载路径）
    MODELS_DIR: str = "/models"
    LORA_DIR: str = "/lora-adapters"

    # 训练任务配置
    DEFAULT_MAX_EPOCHS: int = 3
    DEFAULT_BATCH_SIZE: int = 4
    DEFAULT_LEARNING_RATE: float = 2e-4
    DEFAULT_WARMUP_STEPS: int = 100
    DEFAULT_LOGGING_STEPS: int = 10
    DEFAULT_SAVE_STEPS: int = 500

    # 模型标识
    PLANNER_BASE_MODEL: str = "Qwen2.5-7B"
    REVIEWER_BASE_MODEL: str = "Qwen2.5-3B"
    SAFETY_BASE_MODEL: str = "Qwen2.5-3B"

    # LoRA 超参数
    PLANNER_LORA_RANK: int = 64
    PLANNER_LORA_ALPHA: int = 128
    REVIEWER_LORA_RANK: int = 32
    REVIEWER_LORA_ALPHA: int = 64
    SAFETY_LORA_RANK: int = 32
    SAFETY_LORA_ALPHA: int = 64

    # PPO 强化学习配置
    PPO_CLIP_EPSILON: float = 0.2
    PPO_GAMMA: float = 0.99
    PPO_LAM: float = 0.95
    PPO_LEARNING_RATE: float = 3e-5
    PPO_MAX_SEQ_LENGTH: int = 2048
    PPO_MAX_KL_DIV: float = 0.1
    PPO_BATCH_SIZE: int = 4

    # 数据预处理
    MAX_SEQ_LENGTH: int = 4096
    TRUNCATION_SIDE: str = "left"
    DATA_FORMAT: str = "alpaca"  # 或 sharegpt

    class Config:
        env_file = ".env"
        env_file_encoding = "utf-8"


settings = Settings()
