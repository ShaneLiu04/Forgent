"""PPO 强化学习训练器（基于 TRL / transformers 简单实现）"""
from typing import Dict, List, Optional
import os
import json
import math

import numpy as np


class PPOConfig:
    """PPO 训练配置对象"""

    def __init__(
        self,
        clip_epsilon: float = 0.2,
        gamma: float = 0.99,
        lam: float = 0.95,
        learning_rate: float = 3e-5,
        max_seq_length: int = 2048,
        max_kl_div: float = 0.1,
        batch_size: int = 4,
        epochs: int = 3,
        device: str = "auto",
    ):
        self.clip_epsilon = clip_epsilon
        self.gamma = gamma
        self.lam = lam
        self.learning_rate = learning_rate
        self.max_seq_length = max_seq_length
        self.max_kl_div = max_kl_div
        self.batch_size = batch_size
        self.epochs = epochs
        self.device = device


class PPOTrainer:
    """PPO 强化学习训练器

    基于收集到的 Agent 执行轨迹（observation, action, reward）进行策略更新。
    当前实现为轻量级版本，依赖 transformers + torch 自行实现 PPO 核心逻辑。
    生产环境可替换为 RLlib / TRL 库。
    """

    def __init__(self, config: PPOConfig):
        self.config = config
        self._policy_network: Optional[object] = None  # 策略网络占位
        self._value_network: Optional[object] = None   # 价值网络占位
        self._optimizer: Optional[object] = None
        self._step = 0

    # ------------------------------------------------------------------
    # 核心训练接口
    # ------------------------------------------------------------------
    def train(self, trajectories: List[Dict]) -> Dict:
        """
        基于收集的轨迹执行 PPO 训练

        :param trajectories: 轨迹列表，每条轨迹包含：
            {
                "states": List[str],      # 状态/输入文本序列
                "actions": List[str],     # 动作/输出文本序列
                "rewards": List[float],   # 每步奖励
                "values": List[float],    # 每步价值估计（可选）
                "log_probs": List[float], # 旧策略的对数概率（可选）
            }
        :return: 训练统计信息（loss, kl_div, reward_mean 等）
        """
        if not trajectories:
            return {"status": "no_data", "message": "未提供任何轨迹数据"}

        # 1. 计算优势函数（GAE）
        advantages, returns = self._compute_gae(trajectories)

        # 2. 裁剪策略更新（PPO 核心）
        #    生产环境在此处调用真正的模型前向/反向传播
        stats = self._ppo_update(trajectories, advantages, returns)

        self._step += 1
        return stats

    # ------------------------------------------------------------------
    # 优势函数计算（GAE）
    # ------------------------------------------------------------------
    def _compute_gae(
        self, trajectories: List[Dict]
    ) -> tuple[np.ndarray, np.ndarray]:
        """
        使用广义优势估计（GAE）计算优势值与回报值

        :return: (advantages, returns) 两个 NumPy 数组
        """
        all_advantages = []
        all_returns = []

        for traj in trajectories:
            rewards = np.array(traj.get("rewards", []), dtype=np.float32)
            values = np.array(traj.get("values", []), dtype=np.float32)
            n = len(rewards)

            if n == 0:
                continue

            # 若未提供价值估计，则用 0 填充（简化为蒙特卡洛）
            if len(values) == 0:
                values = np.zeros(n, dtype=np.float32)
            if len(values) < n:
                values = np.pad(values, (0, n - len(values)), "constant")

            advantages = np.zeros(n, dtype=np.float32)
            gae = 0.0

            for t in reversed(range(n)):
                next_value = values[t + 1] if t + 1 < n else 0.0
                delta = rewards[t] + self.config.gamma * next_value - values[t]
                gae = delta + self.config.gamma * self.config.lam * gae
                advantages[t] = gae

            returns = advantages + values[:n]
            all_advantages.append(advantages)
            all_returns.append(returns)

        return np.concatenate(all_advantages), np.concatenate(all_returns)

    # ------------------------------------------------------------------
    # PPO 策略更新（占位实现，后续接入真实模型）
    # ------------------------------------------------------------------
    def _ppo_update(
        self,
        trajectories: List[Dict],
        advantages: np.ndarray,
        returns: np.ndarray,
    ) -> Dict:
        """
        PPO 策略更新核心逻辑
        当前为占位实现，打印更新信息并返回模拟统计。
        生产环境需接入 transformers Trainer + torch 优化器。
        """
        total_samples = sum(len(t["rewards"]) for t in trajectories)
        reward_mean = np.mean(
            np.concatenate([np.array(t["rewards"]) for t in trajectories])
        )
        adv_mean = float(np.mean(advantages))
        adv_std = float(np.std(advantages))

        # 模拟 KL 散度（生产环境从模型实际计算）
        simulated_kl = 0.05  # 占位值

        return {
            "step": self._step,
            "total_samples": total_samples,
            "reward_mean": round(float(reward_mean), 4),
            "advantage_mean": round(adv_mean, 4),
            "advantage_std": round(adv_std, 4),
            "kl_divergence": round(simulated_kl, 6),
            "policy_loss": 0.0,  # 占位
            "value_loss": 0.0,   # 占位
            "status": "success",
        }

    # ------------------------------------------------------------------
    # 检查点管理
    # ------------------------------------------------------------------
    def save_checkpoint(self, path: str) -> None:
        """保存训练状态检查点（JSON 元数据 + 网络权重）"""
        os.makedirs(path, exist_ok=True)
        meta = {
            "step": self._step,
            "config": {
                "clip_epsilon": self.config.clip_epsilon,
                "gamma": self.config.gamma,
                "lam": self.config.lam,
                "learning_rate": self.config.learning_rate,
                "max_seq_length": self.config.max_seq_length,
                "max_kl_div": self.config.max_kl_div,
                "batch_size": self.config.batch_size,
                "epochs": self.config.epochs,
            },
        }
        with open(os.path.join(path, "ppo_meta.json"), "w", encoding="utf-8") as f:
            json.dump(meta, f, indent=2, ensure_ascii=False)
        # 若策略网络已加载，可保存 torch 权重：
        # torch.save(self._policy_network.state_dict(), os.path.join(path, "policy.pt"))

    def load_checkpoint(self, path: str) -> None:
        """从检查点恢复训练状态"""
        meta_path = os.path.join(path, "ppo_meta.json")
        if not os.path.exists(meta_path):
            raise FileNotFoundError(f"检查点文件不存在: {meta_path}")
        with open(meta_path, "r", encoding="utf-8") as f:
            meta = json.load(f)
        self._step = meta.get("step", 0)
        # 恢复网络权重（若已保存）
        # policy_path = os.path.join(path, "policy.pt")
        # if os.path.exists(policy_path):
        #     self._policy_network.load_state_dict(torch.load(policy_path))
