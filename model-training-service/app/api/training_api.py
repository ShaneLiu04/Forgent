"""训练任务 REST API，暴露 Planner / Reviewer / Safety / PPO 训练与部署接口"""
import uuid
from typing import Optional

from fastapi import APIRouter, BackgroundTasks, HTTPException
from pydantic import BaseModel, Field

from app.config import settings
from app.training.llama_factory import LLaMAFactoryTrainer, TrainingConfig
from app.training.ppo_trainer import PPOTrainer, PPOConfig
from app.training.data_preprocessor import DataPreprocessor

try:
    from prometheus_client import Counter, Gauge

    TRAINING_JOBS_TOTAL = Counter(
        "model_training_jobs_total",
        "Total number of training jobs submitted",
        ["task_type"]
    )
    TRAINING_JOBS_ACTIVE = Gauge(
        "model_training_jobs_active",
        "Number of currently active training jobs",
        ["task_type"]
    )
    PROMETHEUS_AVAILABLE = True
except ImportError:
    PROMETHEUS_AVAILABLE = False
    TRAINING_JOBS_TOTAL = None
    TRAINING_JOBS_ACTIVE = None

router = APIRouter()

# 内存任务状态表（生产环境建议迁移到 Redis / PostgreSQL）
_job_store: dict = {}

# 预处理器单例
_preprocessor = DataPreprocessor(format_type=settings.DATA_FORMAT, max_seq_length=settings.MAX_SEQ_LENGTH)

# ------------------------------------------------------------------
# 请求模型
# ------------------------------------------------------------------
class PlannerTrainingRequest(BaseModel):
    """Planner 训练请求体"""
    dataset: list = Field(default_factory=list, description="原始训练数据列表")
    dataset_path: Optional[str] = Field(None, description="预先生成的数据集路径（JSON/JSONL）")
    epochs: int = Field(default=settings.DEFAULT_MAX_EPOCHS, ge=1, le=10)
    batch_size: int = Field(default=settings.DEFAULT_BATCH_SIZE, ge=1, le=32)
    learning_rate: float = Field(default=settings.DEFAULT_LEARNING_RATE, gt=0)


class ReviewerTrainingRequest(BaseModel):
    """Reviewer 训练请求体"""
    dataset: list = Field(default_factory=list, description="原始训练数据列表")
    dataset_path: Optional[str] = Field(None, description="预先生成的数据集路径")
    epochs: int = Field(default=settings.DEFAULT_MAX_EPOCHS, ge=1, le=10)
    batch_size: int = Field(default=settings.DEFAULT_BATCH_SIZE, ge=1, le=32)
    learning_rate: float = Field(default=settings.DEFAULT_LEARNING_RATE, gt=0)


class SafetyTrainingRequest(BaseModel):
    """Safety 训练请求体"""
    dataset: list = Field(default_factory=list, description="原始训练数据列表")
    dataset_path: Optional[str] = Field(None, description="预先生成的数据集路径")
    epochs: int = Field(default=settings.DEFAULT_MAX_EPOCHS, ge=1, le=10)
    batch_size: int = Field(default=settings.DEFAULT_BATCH_SIZE, ge=1, le=32)
    learning_rate: float = Field(default=settings.DEFAULT_LEARNING_RATE, gt=0)


class PPOTrainingRequest(BaseModel):
    """PPO 强化学习训练请求体"""
    trajectories: list = Field(default_factory=list, description="Agent 执行轨迹列表")
    epochs: int = Field(default=3, ge=1, le=10)
    batch_size: int = Field(default=4, ge=1, le=32)
    learning_rate: float = Field(default=3e-5, gt=0)
    max_kl_div: float = Field(default=0.1, gt=0)


# ------------------------------------------------------------------
# 辅助函数
# ------------------------------------------------------------------
def _generate_job_id() -> str:
    """生成唯一训练任务 ID"""
    return f"train-{uuid.uuid4().hex[:12]}"


def _register_job(job_id: str, task_type: str, status: str = "pending") -> None:
    """注册新任务到内存状态表"""
    _job_store[job_id] = {
        "job_id": job_id,
        "task_type": task_type,
        "status": status,
        "output_dir": "",
        "message": "",
    }
    if PROMETHEUS_AVAILABLE:
        TRAINING_JOBS_TOTAL.labels(task_type=task_type).inc()
        TRAINING_JOBS_ACTIVE.labels(task_type=task_type).inc()


def _update_job(job_id: str, status: str, output_dir: str = "", message: str = "") -> None:
    """更新任务状态"""
    if job_id in _job_store:
        old_status = _job_store[job_id].get("status")
        task_type = _job_store[job_id].get("task_type", "unknown")
        _job_store[job_id].update({
            "status": status,
            "output_dir": output_dir,
            "message": message,
        })
        if PROMETHEUS_AVAILABLE and old_status not in ("completed", "failed") and status in ("completed", "failed"):
            TRAINING_JOBS_ACTIVE.labels(task_type=task_type).dec()


# ------------------------------------------------------------------
# 训练端点
# ------------------------------------------------------------------
@router.post("/training/planner")
async def train_planner(request: PlannerTrainingRequest, background_tasks: BackgroundTasks):
    """启动 Planner 微调任务（基于 Qwen2.5-7B + LoRA）"""
    job_id = _generate_job_id()
    _register_job(job_id, "planner")

    # 若用户提供了原始数据，先进行预处理
    dataset_path = request.dataset_path
    if not dataset_path and request.dataset:
        processed = _preprocessor.prepare_planner_data(request.dataset)
        dataset_path = f"/tmp/planner_{job_id}.json"
        _preprocessor.save_to_json(processed, dataset_path)

    if not dataset_path:
        raise HTTPException(status_code=400, detail="未提供数据集或原始数据")

    output_dir = f"{settings.LORA_DIR}/planner/{job_id}"

    def _run():
        trainer = LLaMAFactoryTrainer(TrainingConfig(
            model_name="",
            dataset_path=dataset_path,
            output_dir=output_dir,
            task_type="planner",
            num_epochs=request.epochs,
            batch_size=request.batch_size,
            learning_rate=request.learning_rate,
            lora_rank=settings.PLANNER_LORA_RANK,
            lora_alpha=settings.PLANNER_LORA_ALPHA,
        ))
        result = trainer.train_planner(dataset_path, output_dir, job_id)
        _update_job(job_id, result.get("status", "unknown"), output_dir, result.get("message", ""))

    background_tasks.add_task(_run)
    return {"job_id": job_id, "status": "pending", "task": "planner"}


@router.post("/training/reviewer")
async def train_reviewer(request: ReviewerTrainingRequest, background_tasks: BackgroundTasks):
    """启动 Reviewer 微调任务（基于 Qwen2.5-3B + LoRA）"""
    job_id = _generate_job_id()
    _register_job(job_id, "reviewer")

    dataset_path = request.dataset_path
    if not dataset_path and request.dataset:
        processed = _preprocessor.prepare_reviewer_data(request.dataset)
        dataset_path = f"/tmp/reviewer_{job_id}.json"
        _preprocessor.save_to_json(processed, dataset_path)

    if not dataset_path:
        raise HTTPException(status_code=400, detail="未提供数据集或原始数据")

    output_dir = f"{settings.LORA_DIR}/reviewer/{job_id}"

    def _run():
        trainer = LLaMAFactoryTrainer(TrainingConfig(
            model_name="",
            dataset_path=dataset_path,
            output_dir=output_dir,
            task_type="reviewer",
            num_epochs=request.epochs,
            batch_size=request.batch_size,
            learning_rate=request.learning_rate,
            lora_rank=settings.REVIEWER_LORA_RANK,
            lora_alpha=settings.REVIEWER_LORA_ALPHA,
        ))
        result = trainer.train_reviewer(dataset_path, output_dir, job_id)
        _update_job(job_id, result.get("status", "unknown"), output_dir, result.get("message", ""))

    background_tasks.add_task(_run)
    return {"job_id": job_id, "status": "pending", "task": "reviewer"}


@router.post("/training/safety")
async def train_safety(request: SafetyTrainingRequest, background_tasks: BackgroundTasks):
    """启动 Safety 微调任务（基于 Qwen2.5-3B + LoRA）"""
    job_id = _generate_job_id()
    _register_job(job_id, "safety")

    dataset_path = request.dataset_path
    if not dataset_path and request.dataset:
        processed = _preprocessor.prepare_safety_data(request.dataset)
        dataset_path = f"/tmp/safety_{job_id}.json"
        _preprocessor.save_to_json(processed, dataset_path)

    if not dataset_path:
        raise HTTPException(status_code=400, detail="未提供数据集或原始数据")

    output_dir = f"{settings.LORA_DIR}/safety/{job_id}"

    def _run():
        trainer = LLaMAFactoryTrainer(TrainingConfig(
            model_name="",
            dataset_path=dataset_path,
            output_dir=output_dir,
            task_type="safety",
            num_epochs=request.epochs,
            batch_size=request.batch_size,
            learning_rate=request.learning_rate,
            lora_rank=settings.SAFETY_LORA_RANK,
            lora_alpha=settings.SAFETY_LORA_ALPHA,
        ))
        result = trainer.train_safety(dataset_path, output_dir, job_id)
        _update_job(job_id, result.get("status", "unknown"), output_dir, result.get("message", ""))

    background_tasks.add_task(_run)
    return {"job_id": job_id, "status": "pending", "task": "safety"}


@router.post("/training/ppo")
async def train_ppo(request: PPOTrainingRequest, background_tasks: BackgroundTasks):
    """启动 PPO 强化学习训练（基于 RLlib 或本地实现）"""
    job_id = _generate_job_id()
    _register_job(job_id, "ppo")

    if not request.trajectories:
        raise HTTPException(status_code=400, detail="未提供训练轨迹数据")

    output_dir = f"{settings.LORA_DIR}/ppo/{job_id}"

    def _run():
        config = PPOConfig(
            clip_epsilon=settings.PPO_CLIP_EPSILON,
            gamma=settings.PPO_GAMMA,
            lam=settings.PPO_LAM,
            learning_rate=request.learning_rate,
            max_seq_length=settings.PPO_MAX_SEQ_LENGTH,
            max_kl_div=request.max_kl_div,
            batch_size=request.batch_size,
            epochs=request.epochs,
        )
        trainer = PPOTrainer(config)
        stats = trainer.train(request.trajectories)
        trainer.save_checkpoint(output_dir)
        _update_job(job_id, stats.get("status", "unknown"), output_dir, str(stats))

    background_tasks.add_task(_run)
    return {"job_id": job_id, "status": "pending", "task": "ppo"}


# ------------------------------------------------------------------
# 状态查询
# ------------------------------------------------------------------
@router.get("/training/{job_id}/status")
async def get_training_status(job_id: str):
    """查询训练任务状态"""
    if job_id not in _job_store:
        raise HTTPException(status_code=404, detail=f"任务 {job_id} 不存在")
    return _job_store[job_id]


# ------------------------------------------------------------------
# 模型部署
# ------------------------------------------------------------------
@router.post("/training/{job_id}/deploy")
async def deploy_model(job_id: str):
    """将已完成的 LoRA 适配器部署到 vLLM（调用 /v1/load_lora_adapter）"""
    if job_id not in _job_store:
        raise HTTPException(status_code=404, detail=f"任务 {job_id} 不存在")

    job = _job_store[job_id]
    if job["status"] != "completed":
        raise HTTPException(status_code=400, detail="训练尚未完成，无法部署")

    import requests

    task_type = job["task_type"]
    output_dir = job["output_dir"]

    # 根据任务类型选择目标 vLLM 服务
    if task_type == "planner":
        vllm_url = settings.VLLM_PLANNER_URL
        lora_name = "planner"
    elif task_type in ("reviewer", "safety"):
        vllm_url = settings.VLLM_REVIEWER_URL
        lora_name = task_type
    else:
        raise HTTPException(status_code=400, detail=f"不支持部署的任务类型: {task_type}")

    try:
        # 调用 vLLM /v1/load_lora_adapter 加载 LoRA 适配器
        resp = requests.post(
            f"{vllm_url}/v1/load_lora_adapter",
            json={
                "lora_name": lora_name,
                "lora_path": output_dir,
            },
            timeout=120,
        )
        resp.raise_for_status()
        return {
            "job_id": job_id,
            "deploy_status": "success",
            "vllm_endpoint": vllm_url,
            "lora_name": lora_name,
            "lora_path": output_dir,
        }
    except requests.exceptions.RequestException as e:
        raise HTTPException(status_code=500, detail=f"部署失败: {str(e)}")
