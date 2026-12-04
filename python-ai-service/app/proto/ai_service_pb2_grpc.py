# ai_service_pb2_grpc.py - 手动占位实现，兼容 grpcio 接口

import grpc
from app.proto import ai_service_pb2 as pb2


class AiServiceServicer:
    """AiService gRPC 服务实现基类，子类需覆盖各 RPC 方法"""

    async def Embed(self, request: pb2.EmbedRequest, context: grpc.ServicerContext) -> pb2.EmbedResponse:
        context.set_code(grpc.StatusCode.UNIMPLEMENTED)
        context.set_details("Method Embed not implemented!")
        raise NotImplementedError("Method Embed not implemented!")

    async def Rerank(self, request: pb2.RerankRequest, context: grpc.ServicerContext) -> pb2.RerankResponse:
        context.set_code(grpc.StatusCode.UNIMPLEMENTED)
        context.set_details("Method Rerank not implemented!")
        raise NotImplementedError("Method Rerank not implemented!")

    async def Ocr(self, request: pb2.OcrRequest, context: grpc.ServicerContext) -> pb2.OcrResponse:
        context.set_code(grpc.StatusCode.UNIMPLEMENTED)
        context.set_details("Method Ocr not implemented!")
        raise NotImplementedError("Method Ocr not implemented!")

    async def SafetyCheck(self, request: pb2.SafetyCheckRequest, context: grpc.ServicerContext) -> pb2.SafetyCheckResponse:
        context.set_code(grpc.StatusCode.UNIMPLEMENTED)
        context.set_details("Method SafetyCheck not implemented!")
        raise NotImplementedError("Method SafetyCheck not implemented!")

    async def HealthCheck(self, request: pb2.HealthCheckRequest, context: grpc.ServicerContext) -> pb2.HealthCheckResponse:
        context.set_code(grpc.StatusCode.UNIMPLEMENTED)
        context.set_details("Method HealthCheck not implemented!")
        raise NotImplementedError("Method HealthCheck not implemented!")


class AiServiceStub:
    """AiService gRPC 客户端 Stub"""

    def __init__(self, channel: grpc.Channel) -> None:
        self.Embed = channel.unary_unary(
            "/ai_service.AiService/Embed",
            request_serializer=pb2.EmbedRequest.SerializeToString,
            response_deserializer=pb2.EmbedResponse.FromString,
        )
        self.Rerank = channel.unary_unary(
            "/ai_service.AiService/Rerank",
            request_serializer=pb2.RerankRequest.SerializeToString,
            response_deserializer=pb2.RerankResponse.FromString,
        )
        self.Ocr = channel.unary_unary(
            "/ai_service.AiService/Ocr",
            request_serializer=pb2.OcrRequest.SerializeToString,
            response_deserializer=pb2.OcrResponse.FromString,
        )
        self.SafetyCheck = channel.unary_unary(
            "/ai_service.AiService/SafetyCheck",
            request_serializer=pb2.SafetyCheckRequest.SerializeToString,
            response_deserializer=pb2.SafetyCheckResponse.FromString,
        )
        self.HealthCheck = channel.unary_unary(
            "/ai_service.AiService/HealthCheck",
            request_serializer=pb2.HealthCheckRequest.SerializeToString,
            response_deserializer=pb2.HealthCheckResponse.FromString,
        )


def add_AiServiceServicer_to_server(servicer: AiServiceServicer, server: grpc.Server) -> None:
    """将 AiServiceServicer 注册到 gRPC Server"""
    rpc_method_handlers = {
        "Embed": grpc.unary_unary_rpc_method_handler(
            servicer.Embed,
            request_deserializer=pb2.EmbedRequest.FromString,
            response_serializer=pb2.EmbedResponse.SerializeToString,
        ),
        "Rerank": grpc.unary_unary_rpc_method_handler(
            servicer.Rerank,
            request_deserializer=pb2.RerankRequest.FromString,
            response_serializer=pb2.RerankResponse.SerializeToString,
        ),
        "Ocr": grpc.unary_unary_rpc_method_handler(
            servicer.Ocr,
            request_deserializer=pb2.OcrRequest.FromString,
            response_serializer=pb2.OcrResponse.SerializeToString,
        ),
        "SafetyCheck": grpc.unary_unary_rpc_method_handler(
            servicer.SafetyCheck,
            request_deserializer=pb2.SafetyCheckRequest.FromString,
            response_serializer=pb2.SafetyCheckResponse.SerializeToString,
        ),
        "HealthCheck": grpc.unary_unary_rpc_method_handler(
            servicer.HealthCheck,
            request_deserializer=pb2.HealthCheckRequest.FromString,
            response_serializer=pb2.HealthCheckResponse.SerializeToString,
        ),
    }
    generic_handler = grpc.method_handlers_generic_handler(
        "ai_service.AiService", rpc_method_handlers
    )
    server.add_generic_rpc_handlers((generic_handler,))
