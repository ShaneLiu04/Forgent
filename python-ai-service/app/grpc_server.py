# grpc_server.py - gRPC 服务实现

import asyncio
import logging
from typing import NoReturn

import grpc
from app.config import config
from app.proto import ai_service_pb2 as pb2
from app.proto import ai_service_pb2_grpc as pb2_grpc
from app.services.embedding_service import embedding_service
from app.services.ocr_service import ocr_service
from app.services.rerank_service import rerank_service
from app.services.safety_service import safety_service

logger = logging.getLogger(__name__)


class AiServiceServicer(pb2_grpc.AiServiceServicer):
    """
    AiService gRPC 服务实现
    将 gRPC 请求转发到各个业务服务
    """

    async def Embed(self, request: pb2.EmbedRequest, context: grpc.ServicerContext) -> pb2.EmbedResponse:
        """文本向量化 RPC"""
        try:
            embeddings = await embedding_service.embed(request.texts, request.model)
            # 将 numpy 数组转为 Embedding 列表
            embedding_messages = [
                pb2.Embedding(values=emb.tolist()) for emb in embeddings
            ]
            return pb2.EmbedResponse(
                embeddings=embedding_messages,
                dimensions=embedding_service.dimensions,
            )
        except Exception as e:
            logger.error(f"Embed RPC 处理失败: {e}")
            context.set_code(grpc.StatusCode.INTERNAL)
            context.set_details(str(e))
            raise

    async def Rerank(self, request: pb2.RerankRequest, context: grpc.ServicerContext) -> pb2.RerankResponse:
        """文档重排序 RPC"""
        try:
            scores, ranked_indices = await rerank_service.rerank(
                request.query, request.documents, request.model
            )
            return pb2.RerankResponse(
                scores=scores,
                ranked_indices=ranked_indices,
            )
        except Exception as e:
            logger.error(f"Rerank RPC 处理失败: {e}")
            context.set_code(grpc.StatusCode.INTERNAL)
            context.set_details(str(e))
            raise

    async def Ocr(self, request: pb2.OcrRequest, context: grpc.ServicerContext) -> pb2.OcrResponse:
        """OCR 文字识别 RPC"""
        try:
            text, confidence, regions = await ocr_service.ocr(
                request.image_bytes, request.language
            )
            region_messages = [
                pb2.Region(
                    text=r.text,
                    confidence=r.confidence,
                    bounding_box=r.bounding_box,
                )
                for r in regions
            ]
            return pb2.OcrResponse(
                text=text,
                confidence=confidence,
                regions=region_messages,
            )
        except Exception as e:
            logger.error(f"Ocr RPC 处理失败: {e}")
            context.set_code(grpc.StatusCode.INTERNAL)
            context.set_details(str(e))
            raise

    async def SafetyCheck(self, request: pb2.SafetyCheckRequest, context: grpc.ServicerContext) -> pb2.SafetyCheckResponse:
        """安全审查 RPC"""
        try:
            is_safe, risk_score, categories = await safety_service.check(
                request.text, request.check_type
            )
            return pb2.SafetyCheckResponse(
                is_safe=is_safe,
                risk_score=risk_score,
                categories=categories,
            )
        except Exception as e:
            logger.error(f"SafetyCheck RPC 处理失败: {e}")
            context.set_code(grpc.StatusCode.INTERNAL)
            context.set_details(str(e))
            raise

    async def HealthCheck(self, request: pb2.HealthCheckRequest, context: grpc.ServicerContext) -> pb2.HealthCheckResponse:
        """健康检查 RPC"""
        return pb2.HealthCheckResponse(
            healthy=True,
            version="1.0.0",
        )


async def serve_grpc() -> NoReturn:
    """启动 gRPC 异步服务，端口 50051"""
    server = grpc.aio.server(
        options=[
            ("grpc.max_send_message_length", 50 * 1024 * 1024),  # 50MB
            ("grpc.max_receive_message_length", 50 * 1024 * 1024),  # 50MB
        ]
    )
    pb2_grpc.add_AiServiceServicer_to_server(AiServiceServicer(), server)
    server.add_insecure_port(f"[::]:{config.grpc_port}")
    await server.start()
    logger.info(f"gRPC 服务已启动，端口: {config.grpc_port}")
    await server.wait_for_termination()
