# ocr_service.py - OCR 文字识别服务

import io
import logging
from typing import List, Tuple

import numpy as np
from PIL import Image, UnidentifiedImageError
from app.config import config

logger = logging.getLogger(__name__)

# 防止压缩炸弹图片在解码阶段耗尽内存
Image.MAX_IMAGE_PIXELS = 40_000_000


class Region:
    """OCR 文字区域结果"""

    def __init__(self, text: str, confidence: float, bounding_box: List[float]) -> None:
        self.text = text
        self.confidence = confidence
        self.bounding_box = bounding_box


class OcrService:
    """
    OCR 文字识别服务
    使用 EasyOCR 进行多语言文字识别，支持 GPU 加速
    """

    def __init__(self) -> None:
        self._reader = None
        # 解析语言列表
        self._languages = [lang.strip() for lang in config.ocr_language.split(",")]
        self._use_gpu = config.ocr_gpu

    def load_model(self) -> None:
        """启动时加载 OCR 模型，常驻内存"""
        try:
            import easyocr

            logger.info(
                f"正在加载 OCR 模型，语言: {self._languages}，GPU: {self._use_gpu}"
            )
            self._reader = easyocr.Reader(
                self._languages, gpu=self._use_gpu, verbose=False
            )
            logger.info("OCR 模型加载完成")
        except Exception as e:
            logger.error(f"OCR 模型加载失败: {e}")
            raise

    async def ocr(self, image_bytes: bytes, language: str = "") -> Tuple[str, float, List[Region]]:
        """
        对图片进行 OCR 识别

        Args:
            image_bytes: 图片二进制数据
            language: 语言代码（如 'ch_sim', 'en', 'ja'），为空时使用默认配置

        Returns:
            (text, confidence, regions): 合并后的文本、平均置信度、区域列表
        """
        if not image_bytes:
            return "", 0.0, []

        if self._reader is None:
            raise RuntimeError("OCR 模型未加载，请先调用 load_model()")

        # 将 bytes 转为 PIL Image，再转为 numpy array
        try:
            image = Image.open(io.BytesIO(image_bytes))
            image.load()
        except (UnidentifiedImageError, Image.DecompressionBombError, OSError) as exc:
            raise ValueError("图片格式非法或尺寸过大") from exc
        # 确保为 RGB 格式
        if image.mode != "RGB":
            image = image.convert("RGB")
        img_array = np.array(image)

        # 执行 OCR
        results = self._reader.readtext(img_array)
        if len(results) > 1000:
            results = results[:1000]

        # 解析结果
        regions: List[Region] = []
        total_confidence = 0.0
        all_texts: List[str] = []

        for result in results:
            # EasyOCR 返回格式: (bbox, text, confidence)
            bbox, text, conf = result
            regions.append(
                Region(
                    text=text,
                    confidence=float(conf),
                    bounding_box=[coord for point in bbox for coord in point],
                )
            )
            total_confidence += float(conf)
            all_texts.append(text)

        # 计算平均置信度
        avg_confidence = total_confidence / len(results) if results else 0.0

        # 合并文本（按阅读顺序，默认 EasyOCR 已按从上到下排序）
        full_text = "\n".join(all_texts)

        return full_text, avg_confidence, regions

    @property
    def is_loaded(self) -> bool:
        """模型是否已加载"""
        return self._reader is not None


# 全局单例
ocr_service = OcrService()
