# rerank_service.py - 文档重排序服务

import logging
from typing import List, Tuple

import numpy as np
import torch
from app.config import config

logger = logging.getLogger(__name__)


class RerankService:
    """
    文档重排序服务
    使用 cross-encoder 对候选文档进行重排序，支持 GPU 加速和批量处理
    """

    def __init__(self) -> None:
        self._model = None
        self._model_name = config.rerank_model
        self._batch_size = config.rerank_batch_size
        self._device = self._resolve_device(config.rerank_device)

    def _resolve_device(self, device_config: str) -> str:
        """解析设备配置，auto 时自动检测 CUDA 可用性"""
        if device_config == "auto":
            return "cuda" if torch.cuda.is_available() else "cpu"
        return device_config

    def load_model(self) -> None:
        """启动时加载模型，常驻内存"""
        try:
            from sentence_transformers import CrossEncoder

            logger.info(
                f"正在加载 Rerank 模型: {self._model_name}，设备: {self._device}"
            )
            self._model = CrossEncoder(self._model_name, device=self._device)
            logger.info("Rerank 模型加载完成")
        except Exception as e:
            logger.error(f"Rerank 模型加载失败: {e}")
            raise

    async def rerank(
        self, query: str, documents: List[str], model: str = "default"
    ) -> Tuple[List[float], List[int]]:
        """
        对候选文档进行重排序

        Args:
            query: 查询字符串
            documents: 候选文档列表
            model: 模型名称（预留字段，当前使用默认模型）

        Returns:
            (scores, ranked_indices): 分数列表和按分数降序排列的索引列表
        """
        if not documents:
            return [], []

        if self._model is None:
            raise RuntimeError("Rerank 模型未加载，请先调用 load_model()")

        # 构造 query-document 对
        pairs = [[query, doc] for doc in documents]

        # 批量预测，控制 batch size
        scores = self._model.predict(
            pairs,
            batch_size=self._batch_size,
            show_progress_bar=False,
            convert_to_numpy=True,
        )

        # 将 scores 转为列表
        scores_list = scores.tolist() if isinstance(scores, np.ndarray) else list(scores)

        # 按分数降序排序，返回索引
        ranked_indices = sorted(
            range(len(documents)), key=lambda i: scores_list[i], reverse=True
        )

        return scores_list, ranked_indices

    @property
    def is_loaded(self) -> bool:
        """模型是否已加载"""
        return self._model is not None


# 全局单例
rerank_service = RerankService()
