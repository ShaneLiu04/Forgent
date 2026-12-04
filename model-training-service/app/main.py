from fastapi import FastAPI, BackgroundTasks
from fastapi.responses import PlainTextResponse
from app.api.training_api import router

app = FastAPI(title="AgentCraft-Claw Model Training Service", version="1.0.0")
app.include_router(router, prefix="/api/v1")


@app.get("/health")
async def health():
    """健康检查接口，供 Docker / K8s 探针使用"""
    return {"status": "healthy", "service": "model-training"}


@app.get("/metrics", response_class=PlainTextResponse)
async def metrics():
    """Prometheus 指标端点，暴露训练任务数、运行中任务数等"""
    try:
        from prometheus_client import generate_latest, CONTENT_TYPE_LATEST
        return PlainTextResponse(
            content=generate_latest().decode("utf-8"),
            media_type=CONTENT_TYPE_LATEST
        )
    except ImportError:
        return PlainTextResponse(
            content="# Prometheus client not installed\n",
            media_type="text/plain"
        )
