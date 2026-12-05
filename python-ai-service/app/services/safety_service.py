# safety_service.py - 安全审查服务

import logging
from typing import List, Tuple

import torch
from app.config import config

logger = logging.getLogger(__name__)


class SafetyService:
    """
    安全审查服务
    使用 transformers 文本分类模型检测敏感内容
    检查类别：政治敏感、色情、暴力、歧视、违法信息
    """

    # 默认的风险类别映射（根据模型输出标签动态调整）
    DEFAULT_CATEGORIES = [
        "political",
        "pornography",
        "violence",
        "discrimination",
        "illegal",
    ]

    def __init__(self) -> None:
        self._model = None
        self._tokenizer = None
        self._model_name = config.safety_model
        self._device = self._resolve_device(config.safety_device)
        self._threshold = config.safety_threshold

    def _resolve_device(self, device_config: str) -> str:
        """解析设备配置，auto 时自动检测 CUDA 可用性"""
        if device_config == "auto":
            return "cuda" if torch.cuda.is_available() else "cpu"
        return device_config

    def load_model(self) -> None:
        """启动时加载模型，常驻内存"""
        try:
            from transformers import AutoModelForSequenceClassification, AutoTokenizer

            logger.info(
                f"正在加载 Safety 模型: {self._model_name}，设备: {self._device}"
            )
            self._tokenizer = AutoTokenizer.from_pretrained(self._model_name)
            self._model = AutoModelForSequenceClassification.from_pretrained(
                self._model_name
            )
            self._model.to(self._device)
            self._model.eval()
            logger.info("Safety 模型加载完成")
        except Exception as e:
            logger.error(f"Safety 模型加载失败: {e}")
            # 加载失败时提供一个降级模式（基于关键词的简单检测）
            logger.warning("Safety 服务将使用降级模式（关键词检测）")
            self._model = None
            self._tokenizer = None

    async def check(self, text: str, check_type: str = "all") -> Tuple[bool, float, List[str]]:
        """
        对文本进行安全审查

        Args:
            text: 待检查的文本
            check_type: 检查类型（all 或特定类别）

        Returns:
            (is_safe, risk_score, categories): 是否安全、风险分数、触发类别列表
        """
        if not text or not text.strip():
            return True, 0.0, []
        # 模型最大输入 512 token；HTTP/gRPC 入口也要防止超长文本拖垮推理
        if len(text) > 20_000:
            text = text[:20_000]

        if self._model is not None and self._tokenizer is not None:
            return self._model_check(text, check_type)
        else:
            return self._fallback_check(text, check_type)

    def _model_check(self, text: str, check_type: str) -> Tuple[bool, float, List[str]]:
        """使用模型进行安全检测"""
        import torch.nn.functional as F

        inputs = self._tokenizer(
            text,
            return_tensors="pt",
            truncation=True,
            max_length=512,
            padding=True,
        )
        inputs = {k: v.to(self._device) for k, v in inputs.items()}

        with torch.no_grad():
            outputs = self._model(**inputs)
            logits = outputs.logits
            probs = F.softmax(logits, dim=-1)

        # 获取风险分数（假设标签 1 为不安全，0 为安全）
        # 如果模型结构不同，需调整此逻辑
        if probs.shape[-1] == 2:
            risk_score = probs[0][1].item()
        else:
            # 多标签分类，取最大风险值
            risk_score = torch.max(probs[0]).item()

        is_safe = risk_score < self._threshold

        # 确定触发类别
        categories = []
        if not is_safe:
            # 根据模型标签映射到类别
            # 此处简化处理，实际应根据模型标签定义映射
            categories = ["unsafe_content"]

        return is_safe, risk_score, categories

    def _fallback_check(self, text: str, check_type: str) -> Tuple[bool, float, List[str]]:
        """降级模式：基于关键词的简单检测"""
        # 定义各分类的关键词（示例，实际生产环境应使用更完善的词库）
        keyword_map = {
            "political": ["政治", "敏感词", "政府"],
            "pornography": ["色情", "淫秽", "sex"],
            "violence": ["暴力", "杀人", "attack"],
            "discrimination": ["歧视", "种族", "性别歧视"],
            "illegal": ["违法", "犯罪", "drug"],
        }

        text_lower = text.lower()
        categories = []
        max_score = 0.0

        for category, keywords in keyword_map.items():
            if check_type != "all" and category != check_type:
                continue
            for keyword in keywords:
                if keyword in text_lower:
                    categories.append(category)
                    max_score = max(max_score, 0.7)
                    break

        is_safe = len(categories) == 0
        risk_score = 0.0 if is_safe else max_score

        return is_safe, risk_score, list(set(categories))

    @property
    def is_loaded(self) -> bool:
        """模型是否已加载（含降级模式）"""
        return True  # 降级模式始终可用


# 全局单例
safety_service = SafetyService()
