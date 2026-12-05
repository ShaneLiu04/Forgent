# config.py - 配置管理，统一读取环境变量

import os
from dataclasses import dataclass, field
from typing import List

from dotenv import load_dotenv

# 加载 .env 文件
load_dotenv()


@dataclass
class AppConfig:
    """应用配置类"""

    # 服务配置
    grpc_port: int = int(os.getenv("GRPC_PORT", "50051"))
    http_port: int = int(os.getenv("HTTP_PORT", "8080"))
    host: str = os.getenv("HOST", "0.0.0.0")
    log_level: str = os.getenv("LOG_LEVEL", "INFO")
    # 该服务默认只供 Java 后端服务端调用，不面向浏览器；需要跨域时显式配置来源
    cors_origins: List[str] = field(
        default_factory=lambda: [
            origin.strip()
            for origin in os.getenv("CORS_ORIGINS", "").split(",")
            if origin.strip()
        ]
    )

    # Embedding 模型配置
    embedding_model: str = os.getenv(
        "EMBEDDING_MODEL", "sentence-transformers/all-MiniLM-L6-v2"
    )
    embedding_batch_size: int = int(os.getenv("EMBEDDING_BATCH_SIZE", "32"))
    embedding_device: str = os.getenv("EMBEDDING_DEVICE", "auto")

    # Rerank 模型配置
    rerank_model: str = os.getenv(
        "RERANK_MODEL", "cross-encoder/ms-marco-MiniLM-L-6-v2"
    )
    rerank_batch_size: int = int(os.getenv("RERANK_BATCH_SIZE", "32"))
    rerank_device: str = os.getenv("RERANK_DEVICE", "auto")

    # OCR 配置
    ocr_language: str = os.getenv("OCR_LANGUAGE", "ch_sim,en")
    ocr_gpu: bool = os.getenv("OCR_GPU", "true").lower() in ("true", "1", "yes")

    # Safety 配置
    safety_model: str = os.getenv(
        "SAFETY_MODEL", "nicholas-kl/safety-guard"
    )
    safety_device: str = os.getenv("SAFETY_DEVICE", "auto")
    safety_threshold: float = float(os.getenv("SAFETY_THRESHOLD", "0.5"))

    # Prometheus 配置
    metrics_enabled: bool = os.getenv("METRICS_ENABLED", "true").lower() in (
        "true",
        "1",
        "yes",
    )

    def __post_init__(self) -> None:
        """初始化后校验配置"""
        if self.embedding_batch_size < 1:
            self.embedding_batch_size = 32
        if self.rerank_batch_size < 1:
            self.rerank_batch_size = 32


# 全局配置单例
config = AppConfig()
