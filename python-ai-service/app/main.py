# main.py - FastAPI 入口，同时启动 gRPC 服务

import asyncio
import logging
import sys
from contextlib import asynccontextmanager
from typing import List

from fastapi import FastAPI, File, UploadFile
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import PlainTextResponse

from app.config import config
from app.grpc_server import serve_grpc
from app.proto import ai_service_pb2 as pb2
from app.services.embedding_service import embedding_service
from app.services.ocr_service import ocr_service, Region as OcrRegion
from app.services.rerank_service import rerank_service
from app.services.safety_service import safety_service

# 配置日志
logging.basicConfig(
    level=getattr(logging, config.log_level.upper(), logging.INFO),
    format="%(asctime)s - %(name)s - %(levelname)s - %(message)s",
    handlers=[logging.StreamHandler(sys.stdout)],
)
logger = logging.getLogger(__name__)


async def load_all_models() -> None:
    """启动时预加载所有 AI 模型"""
    logger.info("开始预加载 AI 模型...")

    tasks = []
    if config.embedding_model:
        tasks.append(asyncio.to_thread(embedding_service.load_model))
    if config.rerank_model:
        tasks.append(asyncio.to_thread(rerank_service.load_model))
    if config.ocr_language:
        tasks.append(asyncio.to_thread(ocr_service.load_model))
    # Safety 模型也加载
    tasks.append(asyncio.to_thread(safety_service.load_model))

    await asyncio.gather(*tasks, return_exceptions=True)
    logger.info("所有 AI 模型预加载完成")


@asynccontextmanager
async def lifespan(app: FastAPI):
    """应用生命周期管理"""
    # 启动事件
    await load_all_models()
    yield
    # 关闭事件（如有需要可添加清理逻辑）
    logger.info("服务正在关闭...")


app = FastAPI(
    title="AgentCraft-Claw AI Service",
    version="1.0.0",
    description="Python AI 子服务，提供 Embedding、Rerank、OCR、安全审查能力",
    lifespan=lifespan,
)

# CORS 中间件
app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)


@app.post("/api/v1/embed", tags=["Embedding"])
async def embed_texts(texts: List[str], model: str = "default"):
    """文本向量化 HTTP 接口"""
    if not texts:
        return {"error": "texts 不能为空"}

    embeddings = await embedding_service.embed(texts, model)
    return {
        "embeddings": [emb.tolist() for emb in embeddings],
        "dimensions": embedding_service.dimensions,
        "count": len(texts),
    }


@app.post("/api/v1/rerank", tags=["Rerank"])
async def rerank_documents(query: str, documents: List[str], model: str = "default"):
    """文档重排序 HTTP 接口"""
    if not query or not documents:
        return {"error": "query 和 documents 不能为空"}

    scores, ranked_indices = await rerank_service.rerank(query, documents, model)
    return {
        "scores": scores,
        "ranked_indices": ranked_indices,
        "query": query,
    }


@app.post("/api/v1/ocr", tags=["OCR"])
async def ocr_image(image: UploadFile = File(...), language: str = "chi_sim+eng"):
    """OCR 文字识别 HTTP 接口"""
    if not image:
        return {"error": "图片不能为空"}

    image_bytes = await image.read()
    text, confidence, regions = await ocr_service.ocr(image_bytes, language)

    return {
        "text": text,
        "confidence": confidence,
        "regions": [
            {
                "text": r.text,
                "confidence": r.confidence,
                "bounding_box": r.bounding_box,
            }
            for r in regions
        ],
    }


@app.post("/api/v1/safety-check", tags=["Safety"])
async def safety_check(text: str, check_type: str = "all"):
    """安全审查 HTTP 接口"""
    if not text or not text.strip():
        return {"error": "text 不能为空"}

    is_safe, risk_score, categories = await safety_service.check(text, check_type)
    return {
        "is_safe": is_safe,
        "risk_score": risk_score,
        "categories": categories,
    }


@app.get("/health", tags=["Health"])
async def health():
    """健康检查 HTTP 接口"""
    return {
        "status": "healthy",
        "version": "1.0.0",
        "services": {
            "embedding": embedding_service.is_loaded,
            "rerank": rerank_service.is_loaded,
            "ocr": ocr_service.is_loaded,
            "safety": safety_service.is_loaded,
        },
    }


@app.get("/metrics", response_class=PlainTextResponse, tags=["Metrics"])
async def metrics():
    """Prometheus 指标接口"""
    try:
        from prometheus_client import generate_latest, CONTENT_TYPE_LATEST

        return PlainTextResponse(
            content=generate_latest().decode("utf-8"),
            media_type=CONTENT_TYPE_LATEST,
        )
    except ImportError:
        return PlainTextResponse(
            content="# Prometheus client not installed\n",
            media_type="text/plain",
        )


async def main() -> None:
    """主入口：同时启动 gRPC 和 HTTP 服务"""
    import uvicorn

    # 启动 gRPC 服务（后台任务）
    grpc_task = asyncio.create_task(serve_grpc())

    # 启动 FastAPI HTTP 服务（前台）
    uvicorn_config = uvicorn.Config(
        app,
        host=config.host,
        port=config.http_port,
        log_level=config.log_level.lower(),
    )
    server = uvicorn.Server(uvicorn_config)
    await server.serve()

    # 如果 HTTP 服务退出，取消 gRPC 任务
    grpc_task.cancel()
    try:
        await grpc_task
    except asyncio.CancelledError:
        pass


if __name__ == "__main__":
    asyncio.run(main())
