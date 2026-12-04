# ai_service_pb2.py - 手动占位实现，兼容 grpcio 接口
# 使用 JSON 序列化作为简单替代方案，等后续运行 protoc 生成正式代码

import json
from dataclasses import dataclass, field, asdict
from typing import List


@dataclass
class EmbedRequest:
    """文本向量化请求"""
    texts: List[str] = field(default_factory=list)
    model: str = ""

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "EmbedRequest":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.texts = d.get("texts", [])
        self.model = d.get("model", "")


@dataclass
class Embedding:
    """单个向量嵌入"""
    values: List[float] = field(default_factory=list)

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "Embedding":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.values = d.get("values", [])


@dataclass
class EmbedResponse:
    """文本向量化响应"""
    embeddings: List[Embedding] = field(default_factory=list)
    dimensions: int = 0

    def SerializeToString(self) -> bytes:
        payload = {
            "embeddings": [asdict(e) for e in self.embeddings],
            "dimensions": self.dimensions,
        }
        return json.dumps(payload).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "EmbedResponse":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.embeddings = [Embedding(**e) for e in d.get("embeddings", [])]
        self.dimensions = d.get("dimensions", 0)


@dataclass
class RerankRequest:
    """重排序请求"""
    query: str = ""
    documents: List[str] = field(default_factory=list)
    model: str = ""

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "RerankRequest":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.query = d.get("query", "")
        self.documents = d.get("documents", [])
        self.model = d.get("model", "")


@dataclass
class RerankResponse:
    """重排序响应"""
    scores: List[float] = field(default_factory=list)
    ranked_indices: List[int] = field(default_factory=list)

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "RerankResponse":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.scores = d.get("scores", [])
        self.ranked_indices = d.get("ranked_indices", [])


@dataclass
class OcrRequest:
    """OCR 请求"""
    image_bytes: bytes = b""
    language: str = ""

    def SerializeToString(self) -> bytes:
        # image_bytes 需要特殊处理，转为 base64
        import base64
        payload = {
            "image_bytes": base64.b64encode(self.image_bytes).decode("ascii"),
            "language": self.language,
        }
        return json.dumps(payload).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "OcrRequest":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        import base64
        d = json.loads(data.decode("utf-8"))
        self.image_bytes = base64.b64decode(d.get("image_bytes", ""))
        self.language = d.get("language", "")


@dataclass
class Region:
    """OCR 文字区域"""
    text: str = ""
    confidence: float = 0.0
    bounding_box: List[float] = field(default_factory=list)

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "Region":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.text = d.get("text", "")
        self.confidence = d.get("confidence", 0.0)
        self.bounding_box = d.get("bounding_box", [])


@dataclass
class OcrResponse:
    """OCR 响应"""
    text: str = ""
    confidence: float = 0.0
    regions: List[Region] = field(default_factory=list)

    def SerializeToString(self) -> bytes:
        payload = {
            "text": self.text,
            "confidence": self.confidence,
            "regions": [asdict(r) for r in self.regions],
        }
        return json.dumps(payload).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "OcrResponse":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.text = d.get("text", "")
        self.confidence = d.get("confidence", 0.0)
        self.regions = [Region(**r) for r in d.get("regions", [])]


@dataclass
class SafetyCheckRequest:
    """安全审查请求"""
    text: str = ""
    check_type: str = ""

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "SafetyCheckRequest":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.text = d.get("text", "")
        self.check_type = d.get("check_type", "")


@dataclass
class SafetyCheckResponse:
    """安全审查响应"""
    is_safe: bool = True
    risk_score: float = 0.0
    categories: List[str] = field(default_factory=list)

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "SafetyCheckResponse":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.is_safe = d.get("is_safe", True)
        self.risk_score = d.get("risk_score", 0.0)
        self.categories = d.get("categories", [])


@dataclass
class HealthCheckRequest:
    """健康检查请求"""

    def SerializeToString(self) -> bytes:
        return json.dumps({}).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "HealthCheckRequest":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        pass


@dataclass
class HealthCheckResponse:
    """健康检查响应"""
    healthy: bool = True
    version: str = ""

    def SerializeToString(self) -> bytes:
        return json.dumps(asdict(self)).encode("utf-8")

    @classmethod
    def FromString(cls, data: bytes) -> "HealthCheckResponse":
        obj = cls()
        obj.ParseFromString(data)
        return obj

    def ParseFromString(self, data: bytes) -> None:
        d = json.loads(data.decode("utf-8"))
        self.healthy = d.get("healthy", True)
        self.version = d.get("version", "")
