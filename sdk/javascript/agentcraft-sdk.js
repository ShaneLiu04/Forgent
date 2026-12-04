/**
 * AgentCraft-Claw JavaScript SDK
 * 支持浏览器与 Node.js 环境
 */

class AgentCraftClient {
    /**
     * 创建 SDK 客户端实例
     * @param {Object} options
     * @param {string} options.apiKey - API Key
     * @param {string} [options.baseUrl='https://api.agentcraft.com'] - 服务端点
     * @param {string} [options.tenantId] - 租户ID
     */
    constructor({ apiKey, baseUrl = 'https://api.agentcraft.com', tenantId }) {
        this.apiKey = apiKey;
        this.baseUrl = baseUrl.replace(/\/$/, '');
        this.tenantId = tenantId;
    }

    _headers() {
        const headers = {
            'X-API-Key': this.apiKey,
            'Content-Type': 'application/json'
        };
        if (this.tenantId) {
            headers['X-Tenant-Id'] = this.tenantId;
        }
        return headers;
    }

    async _request(path, options = {}) {
        const url = `${this.baseUrl}${path}`;
        const response = await fetch(url, {
            ...options,
            headers: { ...this._headers(), ...(options.headers || {}) }
        });
        if (!response.ok) {
            const text = await response.text().catch(() => '');
            throw new Error(`HTTP ${response.status}: ${text}`);
        }
        return response.json().catch(() => ({}));
    }

    /**
     * 发起问答
     * @param {string} query - 用户问题
     * @param {Object} [options={}] - 选项
     * @param {number[]} [options.kbIds] - 知识库ID列表
     * @returns {Promise<Object>}
     */
    async chat(query, options = {}) {
        const params = new URLSearchParams({ message: query });
        if (options.kbIds && options.kbIds.length) {
            params.set('kbIds', options.kbIds.join(','));
        }
        return this._request(`/api/v2/chat/stream?${params.toString()}`, { method: 'GET' });
    }

    /**
     * 流式问答（SSE）
     * @param {string} query - 用户问题
     * @param {Function} onMessage - 消息回调 (data) => void
     * @param {Object} [options={}] - 选项
     * @param {number[]} [options.kbIds] - 知识库ID列表
     */
    async streamChat(query, onMessage, options = {}) {
        const params = new URLSearchParams({ message: query });
        if (options.kbIds && options.kbIds.length) {
            params.set('kbIds', options.kbIds.join(','));
        }
        const url = `${this.baseUrl}/api/v2/chat/stream?${params.toString()}`;
        const eventSource = new EventSource(url, {
            headers: { 'X-API-Key': this.apiKey, ...(this.tenantId ? { 'X-Tenant-Id': this.tenantId } : {}) }
        });
        eventSource.onmessage = (event) => {
            try {
                onMessage(JSON.parse(event.data));
            } catch {
                onMessage(event.data);
            }
        };
        eventSource.onerror = (err) => {
            console.error('[AgentCraftSDK] SSE 错误:', err);
            eventSource.close();
        };
        // 返回关闭函数
        return () => eventSource.close();
    }

    /**
     * 上传文档
     * @param {File|Blob} file - 文件对象
     * @param {string} kbName - 知识库名称
     * @returns {Promise<Object>}
     */
    async uploadDocument(file, kbName) {
        const formData = new FormData();
        formData.append('file', file);
        formData.append('name', kbName);
        formData.append('category', 'default');
        const url = `${this.baseUrl}/api/v2/kb/upload`;
        const response = await fetch(url, {
            method: 'POST',
            headers: { 'X-API-Key': this.apiKey, ...(this.tenantId ? { 'X-Tenant-Id': this.tenantId } : {}) },
            body: formData
        });
        if (!response.ok) {
            const text = await response.text().catch(() => '');
            throw new Error(`HTTP ${response.status}: ${text}`);
        }
        return response.json().catch(() => ({}));
    }

    /**
     * 创建知识库（预留扩展接口）
     * @param {string} name - 名称
     * @param {string} description - 描述
     * @returns {Promise<Object>}
     */
    async createKnowledgeBase(name, description) {
        throw new Error('请使用 uploadDocument 方法上传文件并创建知识库');
    }

    /**
     * 列出知识库
     * @param {Object} [options={}] - 选项
     * @param {number} [options.page=1] - 页码
     * @param {number} [options.size=10] - 每页大小
     * @param {string} [options.category] - 分类
     * @returns {Promise<Object>}
     */
    async listKnowledgeBases(options = {}) {
        const params = new URLSearchParams();
        params.set('page', String(options.page || 1));
        params.set('size', String(options.size || 10));
        if (options.category) params.set('category', options.category);
        return this._request(`/api/v2/kb/list?${params.toString()}`, { method: 'GET' });
    }

    /**
     * 获取知识库详情
     * @param {number} kbId - 知识库ID
     * @returns {Promise<Object>}
     */
    async getKnowledgeBase(kbId) {
        return this._request(`/api/v2/kb/${kbId}`, { method: 'GET' });
    }

    /**
     * 删除知识库
     * @param {number} kbId - 知识库ID
     * @returns {Promise<Object>}
     */
    async deleteKnowledgeBase(kbId) {
        return this._request(`/api/v2/kb/${kbId}`, { method: 'DELETE' });
    }

    /**
     * 查询 Craft 状态
     * @param {string} craftId - Craft ID
     * @returns {Promise<Object>}
     */
    async getCraftStatus(craftId) {
        return this._request(`/api/craft/${craftId}/status`, { method: 'GET' });
    }

    /**
     * 提交 Craft 反馈
     * @param {string} craftId - Craft ID
     * @param {number} rating - 评分
     * @param {string} [comment] - 评论
     * @returns {Promise<Object>}
     */
    async submitCraftFeedback(craftId, rating, comment) {
        return this._request(`/api/craft/${craftId}/feedback`, {
            method: 'POST',
            body: JSON.stringify({ rating, comment })
        });
    }
}

// CommonJS / ES Module 兼容导出
if (typeof module !== 'undefined' && module.exports) {
    module.exports = { AgentCraftClient };
}
if (typeof window !== 'undefined') {
    window.AgentCraftClient = AgentCraftClient;
}
