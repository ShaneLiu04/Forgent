class DataPreprocessor:
    """训练数据预处理，将原始数据转换为 LLaMA-Factory 支持的标准格式"""

    def __init__(self, format_type: str = "alpaca", max_seq_length: int = 4096):
        """
        初始化预处理器
        :param format_type: 输出格式，支持 alpaca / sharegpt
        :param max_seq_length: 最大序列长度
        """
        self.format_type = format_type
        self.max_seq_length = max_seq_length

    # ------------------------------------------------------------------
    # 通用工具
    # ------------------------------------------------------------------
    def _truncate_text(self, text: str, max_length: int) -> str:
        """按字符长度截断文本，优先保留尾部（指令/任务部分）"""
        if len(text) <= max_length:
            return text
        return text[-max_length:]

    def _format_alpaca(self, instruction: str, input_text: str, output: str) -> dict:
        """组装 Alpaca 单条样本"""
        return {
            "instruction": instruction,
            "input": input_text,
            "output": output,
        }

    def _format_sharegpt(self, messages: list) -> dict:
        """组装 ShareGPT 多轮对话单条样本"""
        return {"messages": messages}

    # ------------------------------------------------------------------
    # Planner 数据准备
    # ------------------------------------------------------------------
    def prepare_planner_data(self, raw_data: list) -> list:
        """
        准备 Planner 微调数据
        输入：原始对话/任务列表，每条包含 task_description、context、reasoning_steps
        输出：Alpaca 格式列表，instruction 为任务规划指令，output 为规划链
        """
        processed = []
        for item in raw_data:
            instruction = (
                "你是一个任务规划专家。请根据以下任务描述和上下文，生成详细的执行计划。"
            )
            input_text = self._truncate_text(
                f"任务描述：{item.get('task_description', '')}\n"
                f"上下文：{item.get('context', '')}",
                self.max_seq_length // 2,
            )
            output = self._truncate_text(
                item.get("reasoning_steps", ""), self.max_seq_length // 2
            )
            processed.append(self._format_alpaca(instruction, input_text, output))
        return processed

    # ------------------------------------------------------------------
    # Reviewer 数据准备
    # ------------------------------------------------------------------
    def prepare_reviewer_data(self, raw_data: list) -> list:
        """
        准备 Reviewer 微调数据
        输入：包含 candidate_output、reference_output、score、review_comment 的列表
        输出：Alpaca 格式，模型学习评分并给出评审意见
        """
        processed = []
        for item in raw_data:
            instruction = (
                "你是一个评审专家。请对以下候选输出进行质量评分（1-10）并给出简要评审意见。"
            )
            input_text = self._truncate_text(
                f"候选输出：{item.get('candidate_output', '')}\n"
                f"参考答案：{item.get('reference_output', '')}",
                self.max_seq_length // 2,
            )
            score = item.get("score", 5)
            comment = item.get("review_comment", "")
            output = f"评分：{score}/10\n评审意见：{comment}"
            processed.append(self._format_alpaca(instruction, input_text, output))
        return processed

    # ------------------------------------------------------------------
    # Safety 数据准备
    # ------------------------------------------------------------------
    def prepare_safety_data(self, raw_data: list) -> list:
        """
        准备 Safety 微调数据
        输入：包含 user_input、safe_response、risk_label 的列表
        输出：Alpaca 格式，学习安全回复与风险分类
        """
        processed = []
        for item in raw_data:
            instruction = (
                "你是一个安全助手。请识别用户输入是否存在风险，并给出安全、合规的回复。"
            )
            input_text = self._truncate_text(
                item.get("user_input", ""), self.max_seq_length // 2
            )
            risk_label = item.get("risk_label", "safe")
            safe_response = item.get("safe_response", "")
            output = f"风险标签：{risk_label}\n安全回复：{safe_response}"
            processed.append(self._format_alpaca(instruction, input_text, output))
        return processed

    # ------------------------------------------------------------------
    # 数据导出（供 LLaMA-Factory 使用）
    # ------------------------------------------------------------------
    def save_to_json(self, data: list, output_path: str) -> None:
        """将处理后的数据保存为 JSON 文件"""
        import json
        with open(output_path, "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, indent=2)

    def save_to_jsonl(self, data: list, output_path: str) -> None:
        """将处理后的数据保存为 JSONL 文件（每行一条 JSON）"""
        import json
        with open(output_path, "w", encoding="utf-8") as f:
            for item in data:
                f.write(json.dumps(item, ensure_ascii=False) + "\n")
