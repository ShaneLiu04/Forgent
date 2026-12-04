"""LLaMA-Factory 训练封装，支持 Planner / Reviewer / Safety 三种微调任务"""
import os
import subprocess
import json
from dataclasses import dataclass, asdict
from typing import Optional, List

from app.config import settings


@dataclass
class TrainingConfig:
    """通用训练配置对象"""
    model_name: str                    # 基座模型名称或路径
    dataset_path: str                  # 训练数据路径（JSON / JSONL）
    output_dir: str                    # 输出目录（LoRA 适配器保存位置）
    task_type: str                     # 任务类型：planner / reviewer / safety
    lora_rank: int = 64                # LoRA 秩
    lora_alpha: int = 128              # LoRA 缩放系数
    learning_rate: float = 2e-4      # 学习率
    batch_size: int = 4                # 单设备 batch size
    num_epochs: int = 3                # 训练轮数
    max_seq_length: int = 4096       # 最大序列长度
    warmup_steps: int = 100          # 预热步数
    logging_steps: int = 10            # 日志间隔步数
    save_steps: int = 500              # 保存间隔步数
    fp16: bool = True                  # 混合精度训练
    gradient_accumulation_steps: int = 4
    device: str = "auto"               # 设备选择


class LLaMAFactoryTrainer:
    """LLaMA-Factory 训练封装器

    通过调用 LLaMA-Factory CLI 或 transformers 库进行 LoRA 微调。
    若 LLaMA-Factory 未安装，自动降级为 transformers + PEFT 本地训练。
    """

    def __init__(self, config: TrainingConfig):
        self.config = config
        self._job_status: dict = {}  # 任务状态缓存

    # ------------------------------------------------------------------
    # 公共工具
    # ------------------------------------------------------------------
    def _build_base_args(self) -> List[str]:
        """构建 LLaMA-Factory CLI 通用参数"""
        return [
            "--model_name_or_path", self.config.model_name,
            "--dataset", self.config.dataset_path,
            "--output_dir", self.config.output_dir,
            "--overwrite_output_dir",
            "--per_device_train_batch_size", str(self.config.batch_size),
            "--learning_rate", str(self.config.learning_rate),
            "--num_train_epochs", str(self.config.num_epochs),
            "--max_seq_length", str(self.config.max_seq_length),
            "--warmup_steps", str(self.config.warmup_steps),
            "--logging_steps", str(self.config.logging_steps),
            "--save_steps", str(self.config.save_steps),
            "--gradient_accumulation_steps", str(self.config.gradient_accumulation_steps),
            "--lora_rank", str(self.config.lora_rank),
            "--lora_alpha", str(self.config.lora_alpha),
            "--fp16" if self.config.fp16 else "--bf16",
            "--report_to", "none",  # 禁用 wandb 等外部报告，由服务自行管理
        ]

    def _run_llama_factory_cli(self, extra_args: Optional[List[str]] = None) -> subprocess.CompletedProcess:
        """调用 LLaMA-Factory CLI 执行训练（若可用）"""
        cmd = ["llamafactory-cli", "train"] + self._build_base_args()
        if extra_args:
            cmd.extend(extra_args)
        return subprocess.run(cmd, capture_output=True, text=True, cwd=os.getcwd())

    def _run_transformers_fallback(self, dataset_path: str, output_dir: str) -> dict:
        """
        transformers + PEFT 降级训练方案
        当 LLaMA-Factory CLI 不可用时使用本地 Python 训练逻辑。
        """
        # 预留：使用 transformers.Trainer + PEFT 进行 LoRA 微调
        # 生产环境中需接入 accelerate 和合适的 device_map
        return {
            "status": "fallback",
            "message": "transformers fallback training not yet implemented in this stub",
            "config": asdict(self.config),
        }

    def _update_status(self, job_id: str, status: str, detail: Optional[dict] = None):
        """更新任务状态"""
        self._job_status[job_id] = {
            "status": status,
            "detail": detail or {},
        }

    # ------------------------------------------------------------------
    # 三种角色训练入口
    # ------------------------------------------------------------------
    def train_planner(self, dataset_path: str, output_dir: str, job_id: Optional[str] = None) -> dict:
        """
        训练 Planner 微调模型

        基座模型：Qwen2.5-7B
        LoRA: rank=64, alpha=128
        学习率: 2e-4
        batch_size: 4
        epochs: 3
        """
        self.config.model_name = os.path.join(settings.MODELS_DIR, settings.PLANNER_BASE_MODEL)
        self.config.dataset_path = dataset_path
        self.config.output_dir = output_dir
        self.config.lora_rank = settings.PLANNER_LORA_RANK
        self.config.lora_alpha = settings.PLANNER_LORA_ALPHA
        self.config.task_type = "planner"

        if job_id:
            self._update_status(job_id, "running", {"task": "planner", "output_dir": output_dir})

        try:
            # 优先尝试 LLaMA-Factory CLI
            result = self._run_llama_factory_cli()
            if result.returncode == 0:
                self._update_status(job_id, "completed", {"stdout": result.stdout[:500]})
                return {"status": "completed", "job_id": job_id, "output_dir": output_dir}
            else:
                # CLI 失败，降级 fallback
                fallback = self._run_transformers_fallback(dataset_path, output_dir)
                self._update_status(job_id, "fallback", fallback)
                return fallback
        except FileNotFoundError:
            # LLaMA-Factory 未安装，直接 fallback
            fallback = self._run_transformers_fallback(dataset_path, output_dir)
            self._update_status(job_id, "fallback", fallback)
            return fallback

    def train_reviewer(self, dataset_path: str, output_dir: str, job_id: Optional[str] = None) -> dict:
        """
        训练 Reviewer 微调模型

        基座模型：Qwen2.5-3B
        LoRA: rank=32, alpha=64
        """
        self.config.model_name = os.path.join(settings.MODELS_DIR, settings.REVIEWER_BASE_MODEL)
        self.config.dataset_path = dataset_path
        self.config.output_dir = output_dir
        self.config.lora_rank = settings.REVIEWER_LORA_RANK
        self.config.lora_alpha = settings.REVIEWER_LORA_ALPHA
        self.config.task_type = "reviewer"

        if job_id:
            self._update_status(job_id, "running", {"task": "reviewer", "output_dir": output_dir})

        try:
            result = self._run_llama_factory_cli()
            if result.returncode == 0:
                self._update_status(job_id, "completed", {"stdout": result.stdout[:500]})
                return {"status": "completed", "job_id": job_id, "output_dir": output_dir}
            else:
                fallback = self._run_transformers_fallback(dataset_path, output_dir)
                self._update_status(job_id, "fallback", fallback)
                return fallback
        except FileNotFoundError:
            fallback = self._run_transformers_fallback(dataset_path, output_dir)
            self._update_status(job_id, "fallback", fallback)
            return fallback

    def train_safety(self, dataset_path: str, output_dir: str, job_id: Optional[str] = None) -> dict:
        """
        训练 Safety 微调模型

        基座模型：Qwen2.5-3B
        全参数微调或 LoRA（视数据量决定）
        """
        self.config.model_name = os.path.join(settings.MODELS_DIR, settings.SAFETY_BASE_MODEL)
        self.config.dataset_path = dataset_path
        self.config.output_dir = output_dir
        self.config.lora_rank = settings.SAFETY_LORA_RANK
        self.config.lora_alpha = settings.SAFETY_LORA_ALPHA
        self.config.task_type = "safety"

        if job_id:
            self._update_status(job_id, "running", {"task": "safety", "output_dir": output_dir})

        try:
            result = self._run_llama_factory_cli()
            if result.returncode == 0:
                self._update_status(job_id, "completed", {"stdout": result.stdout[:500]})
                return {"status": "completed", "job_id": job_id, "output_dir": output_dir}
            else:
                fallback = self._run_transformers_fallback(dataset_path, output_dir)
                self._update_status(job_id, "fallback", fallback)
                return fallback
        except FileNotFoundError:
            fallback = self._run_transformers_fallback(dataset_path, output_dir)
            self._update_status(job_id, "fallback", fallback)
            return fallback

    # ------------------------------------------------------------------
    # 状态查询
    # ------------------------------------------------------------------
    def get_status(self, job_id: str) -> Optional[dict]:
        """查询指定任务 ID 的训练状态"""
        return self._job_status.get(job_id)

    def list_jobs(self) -> List[str]:
        """列出所有已注册的任务 ID"""
        return list(self._job_status.keys())
