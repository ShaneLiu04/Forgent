import json
import requests
from typing import List, Optional, Dict, Any, Iterator


class AgentCraftClient:
    """AgentCraft-Claw Python SDK 客户端

    支持问答、流式问答、知识库管理、文档上传等核心能力。
    """

    def __init__(self, api_key: str, base_url: str = "https://api.agentcraft.com", tenant_id: Optional[str] = None):
        """初始化客户端

        Args:
            api_key: API Key（格式：ac_ 前缀 + 32 位随机字符串）
            base_url: 服务端点地址
            tenant_id: 租户ID（可选）
        """
        self.api_key = api_key
        self.base_url = base_url.rstrip("/")
        self.tenant_id = tenant_id
        self._session = requests.Session()
        self._session.headers.update({
            "X-API-Key": api_key,
            "Content-Type": "application/json"
        })
        if tenant_id:
            self._session.headers["X-Tenant-Id"] = tenant_id

    def _request(self, method: str, path: str, **kwargs) -> Dict[str, Any]:
        """发送 HTTP 请求并统一处理响应"""
        url = f"{self.base_url}{path}"
        response = self._session.request(method, url, **kwargs)
        response.raise_for_status()
        return response.json()

    def chat(self, query: str, kb_ids: Optional[List[int]] = None, stream: bool = False) -> Dict[str, Any]:
        """发起智能问答

        Args:
            query: 用户问题
            kb_ids: 限定知识库ID列表
            stream: 是否使用流式接口（SSE）

        Returns:
            API 响应 JSON
        """
        if stream:
            return self._stream_chat(query, kb_ids)
        params = {"message": query}
        if kb_ids:
            params["kbIds"] = ",".join(map(str, kb_ids))
        return self._request("GET", "/api/v2/chat/stream", params=params, stream=False)

    def _stream_chat(self, query: str, kb_ids: Optional[List[int]] = None) -> Iterator[str]:
        """流式问答（SSE 内部封装）"""
        params = {"message": query}
        if kb_ids:
            params["kbIds"] = ",".join(map(str, kb_ids))
        response = self._session.get(f"{self.base_url}/api/v2/chat/stream", params=params, stream=True)
        response.raise_for_status()
        for line in response.iter_lines():
            if line:
                yield line.decode("utf-8")

    def upload_document(self, file_path: str, kb_name: str) -> Dict[str, Any]:
        """上传文档并创建知识库

        Args:
            file_path: 本地文件路径
            kb_name: 知识库名称

        Returns:
            API 响应 JSON
        """
        with open(file_path, "rb") as f:
            files = {"file": (file_path.split("/")[-1], f)}
            data = {"name": kb_name, "category": "default"}
            response = self._session.post(f"{self.base_url}/api/v2/kb/upload", files=files, data=data)
        response.raise_for_status()
        return response.json()

    def create_knowledge_base(self, name: str, description: Optional[str] = None) -> Dict[str, Any]:
        """创建知识库（纯元数据，不含文件）

        注意：当前后端仅支持上传文件时创建知识库，此方法预留为扩展接口。
        """
        # 当前系统通过 upload 接口创建知识库，此处返回提示
        raise NotImplementedError("请使用 upload_document 方法上传文件并创建知识库")

    def list_knowledge_bases(self, page: int = 1, size: int = 10, category: Optional[str] = None) -> Dict[str, Any]:
        """列出知识库

        Args:
            page: 页码
            size: 每页大小
            category: 分类筛选

        Returns:
            API 响应 JSON
        """
        params = {"page": page, "size": size}
        if category:
            params["category"] = category
        return self._request("GET", "/api/v2/kb/list", params=params)

    def get_knowledge_base(self, kb_id: int) -> Dict[str, Any]:
        """获取知识库详情

        Args:
            kb_id: 知识库ID

        Returns:
            API 响应 JSON
        """
        return self._request("GET", f"/api/v2/kb/{kb_id}")

    def delete_knowledge_base(self, kb_id: int) -> Dict[str, Any]:
        """删除知识库

        Args:
            kb_id: 知识库ID

        Returns:
            API 响应 JSON
        """
        return self._request("DELETE", f"/api/v2/kb/{kb_id}")

    def get_craft_status(self, craft_id: str) -> Dict[str, Any]:
        """查询 Craft 任务状态

        Args:
            craft_id: Craft ID

        Returns:
            API 响应 JSON
        """
        return self._request("GET", f"/api/craft/{craft_id}/status")

    def submit_craft_feedback(self, craft_id: str, rating: int, comment: Optional[str] = None) -> Dict[str, Any]:
        """提交 Craft 反馈

        Args:
            craft_id: Craft ID
            rating: 评分
            comment: 评论

        Returns:
            API 响应 JSON
        """
        payload = {"rating": rating}
        if comment:
            payload["comment"] = comment
        return self._request("POST", f"/api/craft/{craft_id}/feedback", json=payload)

    def list_conversations(self, current: int = 1, size: int = 20) -> Dict[str, Any]:
        """获取会话列表

        Args:
            current: 当前页
            size: 每页大小

        Returns:
            API 响应 JSON
        """
        return self._request("GET", "/api/v2/chat/conversations", params={"current": current, "size": size})
