# embedding_service.py - 文本向量化服务

import logging
from typing import List

import numpy as np
import torch
from app.config import config

logger = logging.getLogger(__name__)


class EmbeddingService:
    """
    文本向量化服务
    使用 sentence-transformers 进行文本嵌入，支持 GPU 加速和批量处理
    """

    def __init__(self) -> None:
        self._model = None
        self._model_name = config.embedding_model
        self._batch_size = config.embedding_batch_size
        self._device = self._resolve_device(config.embedding_device)
        self._dimensions = 0

    def _resolve_device(self, device_config: str) -> str:
        """解析设备配置，auto 时自动检测 CUDA 可用性"""
        if device_config == "auto":
            return "cuda" if torch.cuda.is_available() else "cpu"
        return device_config

    def load_model(self) -> None:
        """启动时加载模型，常驻内存"""
        try:
            from sentence_transformers import SentenceTransformer

            logger.info(
                f"正在加载 Embedding 模型: {self._model_name}，设备: {self._device}"
            )
            self._model = SentenceTransformer(self._model_name, device=self._device)
            self._dimensions = self._model.get_sentence_embedding_dimension()
            logger.info(
                f"Embedding 模型加载完成，维度: {self._dimensions}"
            )
        except Exception as e:
            logger.error(f"Embedding 模型加载失败: {e}")
            raise

    async def embed(self, texts: List[str], model: str = "default") -> np.ndarray:
        """
        对文本列表进行向量化

        Args:
            texts: 待向量化的文本列表
            model: 模型名称（预留字段，当前使用默认模型）

        Returns:
            numpy 数组，形状为 (len(texts), dimensions)
        """
        if not texts:
            return np.array([])

        if self._model is None:
            raise RuntimeError("Embedding 模型未加载，请先调用 load_model()")

        # 批量处理，控制 batch size
        embeddings = self._model.encode(
            texts,
            batch_size=self._batch_size,
            show_progress_bar=False,
            convert_to_numpy=True,
        )

        return np.array(embeddings)

    @property
    def dimensions(self) -> int:
        """获取向量维度"""
        return self._dimensions

    @property
    def is_loaded(self) -> bool:
        """模型是否已加载"""
        return self._model is not None


# 全局单例
embedding_service = EmbeddingService()
